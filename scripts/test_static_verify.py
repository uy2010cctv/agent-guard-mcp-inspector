"""Adversarial tests prove the verifier rejects broken contracts; all scratch writes stay in this project."""
import shutil
import tempfile
import unittest
from pathlib import Path
from static_verify import ROOT, ContractError, kotlin_code, verify

class LexicalTests(unittest.TestCase):
    def test_strings_comments_and_interpolations(self):
        kotlin_code('package test\n/* { /* nested */ } */ fun x() = "${listOf(1, 2)}" // ]\n')
        kotlin_code('fun x() = """{ text } ${"}"}"""')
    def test_broken_delimiters(self):
        for source in ('fun x( { }', 'fun x() = "${listOf(1, 2]}"', '/* never closed', 'val x = "broken'):
            with self.subTest(source=source), self.assertRaises(ContractError): kotlin_code(source)

class MutationTests(unittest.TestCase):
    def setUp(self):
        self.scratch = tempfile.TemporaryDirectory(prefix='.static-tests-', dir=ROOT)
        self.addCleanup(self.scratch.cleanup)
        self.project = Path(self.scratch.name)/'project'
        shutil.copytree(ROOT, self.project, ignore=shutil.ignore_patterns('.static-tests-*','__pycache__','.gradle','.intellijPlatform','build'))
    def change(self, path, old, new):
        p=self.project/path; text=p.read_text(); self.assertIn(old,text); p.write_text(text.replace(old,new))
    def broken(self):
        with self.assertRaises((ContractError, ValueError)): verify(self.project)
    def test_baseline(self): self.assertTrue(verify(self.project))
    def test_missing_class(self):
        self.change('src/main/resources/META-INF/plugin.xml','ide.AgentGuardInspection','ide.MissingInspection'); self.broken()
    def test_unknown_extension(self):
        self.change('src/main/resources/META-INF/plugin.xml','<notificationGroup ','<madeUpExtension '); self.broken()
    def test_icon_dimensions(self):
        self.change('src/main/resources/META-INF/pluginIcon.svg','width="40"','width="32"'); self.broken()
    def test_mismatched_package(self):
        self.change('src/main/kotlin/com/xiatree/agentguard/model/Models.kt','package com.xiatree.agentguard.model','package wrong'); self.broken()
    def test_license_bypass(self):
        p=self.project/'src/main/kotlin/com/xiatree/agentguard/licensing/MarketplaceLicenseChecker.kt'
        p.write_text(p.read_text()+'\nfun bypass() = System.getProperty("pro")\n'); self.broken()
    def test_jdk_mismatch(self):
        self.change('.github/workflows/build-and-verify.yml',"java-version: '21'","java-version: '17'"); self.broken()
    def test_product_code(self):
        self.change('src/main/resources/META-INF/plugin.xml','code="AGUARD"','code="MISMATCH"'); self.broken()
    def test_suppressed_ci_failure(self):
        p=self.project/'.github/workflows/build-and-verify.yml'; p.write_text(p.read_text()+'    continue-on-error: true\n'); self.broken()
    def test_kotlin_imbalance(self):
        p=self.project/'src/main/kotlin/com/xiatree/agentguard/model/Models.kt'; p.write_text(p.read_text()+'}\n'); self.broken()
    def test_security_vector_regression(self):
        self.change('src/main/resources/rules/security-rules.json',r'sk-(?:proj-|svcacct-)?',r'unmatchable-(?:proj-|svcacct-)?'); self.broken()

if __name__ == '__main__': unittest.main()
