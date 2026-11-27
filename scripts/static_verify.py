#!/usr/bin/env python3
"""Zero-dependency, read-only structural contracts; not a Kotlin compiler or SDK/XSD verifier.

The supported plugin descriptor schema is explicitly allowlisted in contracts/.
Semantic extension/API validity is still the responsibility of JetBrains Plugin Verifier.
Shared regex vectors are executed in Python and consumed by JUnit on the JVM.
"""
from __future__ import annotations
import json
import re
import ssl
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parents[1]
REQUIRED = [
    'settings.gradle.kts', 'build.gradle.kts', 'gradle.properties', 'gradle/libs.versions.toml',
    '.github/workflows/build-and-verify.yml', 'src/main/resources/META-INF/plugin.xml',
    'README.md', 'marketplace/MARKETPLACE_LISTING.md', 'marketplace/RELEASE_CHECKLIST.md',
    'src/main/resources/inspectionDescriptions/AgentGuard.html', 'contracts/plugin-contract.json',
    'src/main/resources/rules/security-rules.json', 'src/test/resources/security-vectors.json',
]
ENGINE_FILES = ['SecretAndMcpScanner', 'TokenBudgetAnalyzer', 'RuleDriftDetector', 'ReportExporter']

class ContractError(ValueError):
    pass

def require(condition, message):
    if not condition:
        raise ContractError(message)

def kotlin_code(text: str) -> str:
    """Lex Kotlin comments/strings/chars and validate () [] {} including string interpolations."""
    masked = list(text)
    def blank(a, b):
        for j in range(a, b):
            if text[j] != '\n': masked[j] = ' '
    def string(i, quote):
        start = i
        triple = quote == '"' and text.startswith('"""', i)
        delim = '"""' if triple else quote
        i += len(delim)
        while i < len(text):
            if text.startswith(delim, i):
                i += len(delim); blank(start, i); return i
            if not triple and text[i] == '\\':
                i += 2; continue
            if quote == '"' and text.startswith('${', i):
                i = code(i+2, True); continue
            if not triple and text[i] == '\n':
                raise ContractError('newline in Kotlin string or character literal')
            i += 1
        raise ContractError('unterminated Kotlin string or character literal')
    def code(i, interpolation=False):
        stack = []
        while i < len(text):
            if text.startswith('//', i):
                end = text.find('\n', i)
                if end < 0: end = len(text)
                blank(i, end); i = end; continue
            if text.startswith('/*', i):
                start = i; i += 2; depth = 1
                while i < len(text) and depth:
                    if text.startswith('/*', i): depth += 1; i += 2
                    elif text.startswith('*/', i): depth -= 1; i += 2
                    else: i += 1
                require(depth == 0, 'unterminated Kotlin block comment')
                blank(start, i); continue
            c = text[i]
            if c in ('"', "'"):
                i = string(i, c); continue
            if c == '`':
                end = text.find('`', i+1)
                require(end >= 0, 'unterminated Kotlin escaped identifier')
                i = end+1; continue
            if c in '([{': stack.append(c)
            elif c in ')]}':
                if interpolation and c == '}' and not stack: return i+1
                require(bool(stack) and stack.pop() == {')':'(',']':'[','}':'{'}[c], f'unbalanced Kotlin delimiter at offset {i}')
            i += 1
        require(not stack and not interpolation, 'unclosed Kotlin delimiter or interpolation')
        return i
    code(0)
    return ''.join(masked)

def xml(path: Path):
    text = path.read_text(encoding='utf-8')
    require('<!DOCTYPE' not in text.upper() and '<!ENTITY' not in text.upper(), 'XML external declarations forbidden')
    return ET.fromstring(text)

class JObject(list):
    pass

def reference_scan(path, text, rules):
    """Small contract oracle, not a replacement implementation of the Kotlin engine."""
    ids = set()
    reference = re.compile(r'(?:\$\{[A-Za-z_][A-Za-z0-9_]*}|\$[A-Za-z_][A-Za-z0-9_]*|%[A-Za-z_][A-Za-z0-9_]*%|\{\{\s*env\.[A-Za-z_][A-Za-z0-9_]*\s*}})')
    def empty(value): return not value.strip() or value.strip() in ('${}', '${ }', '{{}}', '%%')
    for rule in rules:
        for match in re.finditer(rule['pattern'], text):
            value = match.group(1) if rule['id'] == 'SECRET_GENERIC' else match.group()
            if rule['id'] == 'SECRET_GENERIC' and (reference.fullmatch(value.strip()) or empty(value)): continue
            ids.add(rule['id'])
    if Path(path).name not in ('mcp.json', '.mcp.json', 'claude_desktop_config.json'): return ids
    try:
        value = json.loads(text, object_pairs_hook=JObject, parse_constant=lambda _: (_ for _ in ()).throw(ValueError('nonfinite')))
    except (ValueError, RecursionError):
        return ids | {'INVALID_JSON'}
    if not isinstance(value, JObject): ids.add('INVALID_MCP')
    def walk(value, context=''):
        if isinstance(value, JObject):
            seen = set()
            for key, child in value:
                if key in seen: ids.add('DUPLICATE_NAME')
                seen.add(key)
                if isinstance(child, str):
                    if re.fullmatch(r'.*(?:api[_-]?key|token|password|passwd|secret|authorization|credential).*', key, re.I):
                        if empty(child): ids.add('EMPTY_ENV')
                        elif not reference.fullmatch(child.strip()): ids.add('SECRET_GENERIC')
                    if key in ('url', 'serverUrl', 'endpoint'):
                        try:
                            u = urlsplit(child)
                            if u.scheme not in ('http', 'https') or not u.hostname or (u.scheme == 'http' and u.hostname.lower() not in ('localhost', '127.0.0.1', '::1')): ids.add('INSECURE_URL')
                            if u.username is not None or re.search(r'[?&](?:token|key|api_key|secret|password)=', child, re.I): ids.add('URL_CREDENTIALS')
                        except ValueError: ids.add('INSECURE_URL')
                walk(child, key)
            obj = dict(value)
            command = obj.get('command')
            args = obj.get('args', [])
            if isinstance(command, str):
                args = [x for x in args if isinstance(x, str)] if isinstance(args, list) else []
                if re.split(r'[/\\]', command)[-1].lower() in ('sh','bash','zsh','cmd','cmd.exe','powershell','pwsh') and any(x.lower() in ('-c','/c','-command','-enc','-encodedcommand') for x in args): ids.add('SHELL_EXECUTION')
                combined = ' '.join([command]+args)
                if re.search(r'[;|`]|\$\(', combined): ids.add('COMMAND_INJECTION')
                for rule in rules:
                    if not rule['id'].startswith('SECRET_') and re.search(rule['pattern'], combined): ids.add(rule['id'])
        elif isinstance(value, list):
            if context == 'tools':
                seen = set()
                for item in value:
                    name = dict(item).get('name') if isinstance(item, JObject) else item if isinstance(item,str) else None
                    if name is not None:
                        if name in seen: ids.add('DUPLICATE_NAME')
                        seen.add(name)
            for item in value: walk(item, context)
    walk(value)
    return ids

def verify(root: Path = ROOT) -> list[str]:
    messages = []
    for name in REQUIRED:
        require((root/name).is_file(), 'missing '+name)
    require(not any(p.is_symlink() for p in root.rglob('*')), 'project must not contain symlinks')
    sources = {}; code_by_path = {}
    for relative in ('src/main/kotlin', 'src/test/kotlin'):
        for path in sorted((root/relative).rglob('*.kt')):
            text = path.read_text(encoding='utf-8')
            require(not re.search(r'\b(?:TODO|FIXME|NotImplementedError)\b', text), f'{path.name}: unfinished implementation')
            code = kotlin_code(text); code_by_path[path.relative_to(root).as_posix()] = code
            package = re.search(r'^package\s+([\w.]+)\s*$', code, re.M)
            require(package is not None, f'{path.name}: missing package')
            expected = path.parent.relative_to(root/relative).as_posix().replace('/', '.')
            require(package.group(1) == expected, f'{path.name}: package/path mismatch')
            if relative.endswith('main/kotlin'):
                for name in re.findall(r'^\s*(?:(?:private|internal|data|sealed|enum|open|abstract|fun)\s+)*(?:class|object|interface)\s+(\w+)', code, re.M):
                    sources[package.group(1)+'.'+name] = code
    messages.append(f'Kotlin lexical/package contracts: {len(code_by_path)} files')
    descriptor = xml(root/'src/main/resources/META-INF/plugin.xml')
    contract = json.loads((root/'contracts/plugin-contract.json').read_text())
    require(descriptor.tag == 'idea-plugin', 'plugin root')
    require(not descriptor.attrib, 'unsupported root attributes')
    allowed = {'id','name','version','vendor','description','change-notes','idea-version','depends','product-descriptor','extensions','actions'}
    require(all(node.tag in allowed for node in descriptor), 'unknown plugin schema element')
    require({node.tag for node in descriptor} == allowed, 'descriptor required element missing')
    require(all(len(descriptor.findall(tag)) == 1 for tag in allowed), 'duplicate descriptor element')
    require(descriptor.findtext('id') == 'com.xiatree.agentguard', 'plugin id')
    require(descriptor.findtext('name') == 'Agent Guard & MCP Inspector', 'plugin name')
    require([n.text for n in descriptor.findall('depends')] == ['com.intellij.modules.platform'], 'platform-only dependency violated')
    vendor = descriptor.find('vendor')
    require(vendor.text == 'Xiatree Technology' and vendor.get('url') == 'https://uy2010cctv.github.io/xiatree-ai-tools/', 'vendor identity')
    if vendor.get('email'):
        require(re.fullmatch(r'[^\s@]+@[^\s@]+\.[^\s@]+', vendor.get('email')), 'invalid vendor email')
    product = descriptor.find('product-descriptor')
    require(set(product.attrib) == {'code','release-date','release-version','optional'}, 'product descriptor schema')
    require(product.get('optional') == 'true' and re.fullmatch(r'[A-Z][A-Z0-9]{1,14}', product.get('code','')), 'Freemium product code')
    require(re.fullmatch(r'\d{8}',product.get('release-date','')) and re.fullmatch(r'\d+',product.get('release-version','')), 'release fields')
    extensions = descriptor.find('extensions')
    require(extensions.attrib == {'defaultExtensionNs':'com.intellij'}, 'extension namespace')
    require(sorted(x.tag for x in extensions) == sorted(contract['extensions']), 'extension points must align 1:1')
    references = []
    for node in extensions:
        definition = contract['extensions'][node.tag]
        require(set(node.attrib) == set(definition['attributes']), f'{node.tag}: schema attributes')
        attribute = definition.get('classAttribute')
        if attribute:
            fqcn = node.get(attribute)
            require(fqcn == definition['class'] and fqcn in sources, f'{node.tag}: class reference')
            require(definition['base'] in sources[fqcn], f'{node.tag}: extension interface')
            references.append(fqcn)
    actions = descriptor.find('actions')
    require({n.get('id'):n.get('class') for n in actions} == contract['actions'], 'actions must align 1:1')
    for action in actions:
        require(action.tag == 'action' and set(action.attrib) == {'id','class','text','description'}, 'action schema')
        require(action.get('class') in sources and 'AnAction' in sources[action.get('class')], 'action class not found')
        require(all(n.tag == 'add-to-group' and set(n.attrib) == {'group-id','anchor'} for n in action), 'action placement schema')
        references.append(action.get('class'))
    for node in descriptor.iter():
        for key in ('implementationClass','factoryClass','class','implementation','instance'):
            if key in node.attrib: require(node.get(key) in sources, f'unresolved class {node.get(key)}')
    require(len(references) == len(set(references)), 'duplicate extension/action class')
    status = (root/'src/main/kotlin/com/xiatree/agentguard/ide/AgentTokenStatusWidgetFactory.kt').read_text()
    require(f'WIDGET_ID = "{extensions.find("statusBarWidgetFactory").get("id")}"' in status, 'status widget id')
    inspection = extensions.find('localInspection')
    require(inspection.get('shortName') == 'AgentGuard' and inspection.get('language') == 'ANY', 'inspection scope')
    messages.append(f'Descriptor supported schema + extension/class contracts: {len(references)} references')
    if not vendor.get('email'): messages.append('NOTICE: owner vendor email is not provided; XML email attribute is omitted rather than fabricated.')
    for name in ('pluginIcon.svg','pluginIcon_dark.svg'):
        icon = xml(root/'src/main/resources/META-INF'/name)
        require(icon.tag == '{http://www.w3.org/2000/svg}svg', name+': SVG namespace')
        require(icon.get('width') == '40' and icon.get('height') == '40' and icon.get('viewBox') == '0 0 40 40', name+': 40x40 dimensions')
        require(not any(n.tag.split('}')[-1] in ('script','foreignObject','image','text','filter') for n in icon.iter()), name+': unsupported SVG elements')
        require(not any(k.split('}')[-1] in ('href','src') or k.startswith('on') or 'url(' in v for n in icon.iter() for k,v in n.attrib.items()), name+': external SVG content')
    icon_path = extensions.find('toolWindow').get('icon').lstrip('/')
    require((root/'src/main/resources'/icon_path).is_file(), 'tool window icon missing')
    messages.append('SVG XML, safety and 40x40 icon contracts: passed')
    properties = dict(line.split('=',1) for line in (root/'gradle.properties').read_text().splitlines() if line and not line.startswith('#'))
    build = (root/'build.gradle.kts').read_text(); kotlin_code(build)
    settings = (root/'settings.gradle.kts').read_text(); kotlin_code(settings)
    require(properties.get('pluginSinceBuild') == descriptor.find('idea-version').get('since-build') == '242', 'sinceBuild mismatch')
    require(properties.get('pluginVersion') == descriptor.findtext('version'), 'version mismatch')
    require(properties.get('platformType') == 'IC' and properties.get('platformVersion') == '2024.2.4', 'Community SDK target')
    for fragment in ('alias(libs.plugins.intellij.platform)', 'defaultRepositories()', 'instrumentationTools()', 'pluginVerifier()', 'zipSigner("0.1.43")', 'jvmToolchain(21)', 'JvmTarget.JVM_21', 'useJUnitPlatform()', 'testImplementation(libs.junit.jupiter)', 'testRuntimeOnly(libs.junit.launcher)', 'pluginVerification', 'publishing', 'JETBRAINS_MARKETPLACE_TOKEN', 'FailureLevel.COMPATIBILITY_PROBLEMS', 'FailureLevel.INVALID_PLUGIN'):
        require(fragment in build, 'Gradle missing '+fragment)
    require('org.jetbrains.intellij")' not in build and 'ultimate' not in build.lower(), 'legacy or Ultimate Gradle dependency')
    require(properties.get('kotlin.stdlib.default.dependency') == 'false', 'bundled stdlib policy')
    versions = (root/'gradle/libs.versions.toml').read_text()
    require('gradle = "8.10.2"' in versions, 'Gradle version catalog pin')
    require(re.search(r'intellijPlatform\s*=\s*"2\.2\.1"',versions) and 'org.jetbrains.intellij.platform' in versions, 'Platform Gradle plugin 2.x pin')
    require(re.search(r'kotlin\s*=\s*"2\.0\.21"',versions) and 'junit = "5.11.3"' in versions, 'Kotlin/JUnit pins')
    workflow = (root/'.github/workflows/build-and-verify.yml').read_text()
    require('\t' not in workflow, 'YAML tabs')
    for fragment in ('push:', 'pull_request:', 'workflow_dispatch:', 'runs-on: ubuntu-latest', "java-version: '21'", "gradle-version: '8.10.2'", 'gradle --no-daemon --stacktrace test buildPlugin verifyPlugin', 'build/distributions/*.zip', 'python3 -B scripts/static_verify.py', 'actions/upload-artifact@v4', 'if-no-files-found: error'):
        require(fragment in workflow, 'CI missing '+fragment)
    require(workflow.index('test buildPlugin verifyPlugin') < workflow.index('name: Upload validated Marketplace ZIP'), 'ZIP upload precedes verifier')
    require('continue-on-error' not in workflow and 'publishPlugin' not in workflow, 'CI must gate and never silently publish')
    messages.append('Gradle/JDK/JUnit/CI configuration contracts: passed')
    license_path = root/'src/main/kotlin/com/xiatree/agentguard/licensing/MarketplaceLicenseChecker.kt'
    licensing = license_path.read_text()
    require(f'PRODUCT_CODE = "{product.get("code")}"' in licensing, 'license/descriptor product mismatch')
    for fragment in ('getConfirmationStamp', 'com.intellij.ui.LicensingFacade', 'Signature.getInstance', 'trustedCertificate', 'PKIX', 'EntitlementTier.FREE'):
        require(fragment in licensing, 'licensing contract missing '+fragment)
    production = '\n'.join(p.read_text() for p in (root/'src/main/kotlin').rglob('*.kt'))
    require(not re.search(r'System\.(?:getenv|getProperty)|Boolean\.getBoolean|isUnitTestMode|isInternal\s*\(|forcePro|licenseBypass|skipLicense',production,re.I), 'hardcoded development license escape')
    for action in ('ExportAuditReportAction','InitializeTemplatesAction'):
        require('requirePro' in (root/f'src/main/kotlin/com/xiatree/agentguard/ide/{action}.kt').read_text(), action+': missing entitlement gate')
    require('END OF TERMS AND CONDITIONS' in (root/'src/main/resources/licensing/APACHE-2.0.txt').read_text(), 'bundled Apache terms missing')
    pem = (root/'src/main/resources/licensing/jetbrains-roots.pem').read_text()
    certificates = re.findall(r'-----BEGIN CERTIFICATE-----.*?-----END CERTIFICATE-----',pem,re.S)
    require(len(certificates) == 2, 'two pinned JetBrains roots required')
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_CLIENT)
    context.load_verify_locations(cadata=pem)
    messages.append('Licensing gates, code alignment and pinned certificate parsing: passed')
    rules = json.loads((root/'src/main/resources/rules/security-rules.json').read_text())
    vectors = json.loads((root/'src/test/resources/security-vectors.json').read_text())
    require(len({r['id'] for r in rules}) == len(rules), 'duplicate rule IDs')
    for rule in rules: re.compile(rule['pattern'])
    for vector in vectors:
        sample_text = vector['text'] if 'text' in vector else ''.join(vector['parts'])
        actual = reference_scan(vector['path'], sample_text, rules)
        require(set(vector['expected']) <= actual, f'vector {vector["name"]}: expected {vector["expected"]}, got {sorted(actual)}')
        require(not (set(vector['absent']) & actual), f'vector {vector["name"]}: forbidden findings {actual}')
    covered = {rule for vector in vectors for rule in vector['expected']}
    require(all(r['id'] in covered for r in rules), 'security regex without positive vector')
    test = (root/'src/test/kotlin/com/xiatree/agentguard/SecretAndMcpScannerTest.kt').read_text()
    require('/security-vectors.json' in test and '@TestFactory' in test and 'SecretAndMcpScanner().scan' in test, 'JVM must consume shared vectors')
    for name in ENGINE_FILES+['MarketplaceLicenseChecker']:
        require((root/f'src/test/kotlin/com/xiatree/agentguard/{name}Test.kt').is_file(), 'missing JUnit suite '+name)
    require('/rules/security-rules.json' in (root/'src/main/kotlin/com/xiatree/agentguard/engine/SecurityRules.kt').read_text(), 'JVM shared rules path')
    messages.append(f'Shared security rule/vector consistency: {len(rules)} regex rules, {len(vectors)} vectors passed in Python')
    messages.append('LIMITATION: Kotlin/JUnit execution, SDK semantic schema and Plugin Verifier still require JDK 21 / GitHub Actions.')
    return messages

def main():
    try:
        for message in verify(): print('PASS: '+message)
        print('STATIC CONTRACTS PASSED')
        return 0
    except (ContractError, ValueError, OSError, ET.ParseError, ssl.SSLError) as error:
        print('FAIL: '+str(error), file=sys.stderr)
        return 1

if __name__ == '__main__':
    sys.exit(main())
