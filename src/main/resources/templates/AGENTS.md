# Repository Agent instructions

## Scope
Apply these instructions to this directory and its descendants. Follow more specific instructions in nested directories when they exist.

## Changes
Read the relevant source and lockfile before making changes. Use the package manager selected by the repository lockfile. Keep fixes in source. Preserve unrelated user work.

## Security
Never commit secrets, credentials or private keys. Read credentials from the environment or the client's approved secret store. Never run a downloaded script through a shell. Do not disable sandboxing or TLS certificate checks. Review MCP executable provenance and pin dependency versions before granting access.

## Verification
Run the tests and build commands declared by the repository. Report the actual command, exit status, scope and unverified behavior. Do not claim deployment, compatibility or test success without evidence.

## Agent context
Keep instructions concise. Remove duplicate paragraphs and scope tool access to the minimum required directories. Request confirmation before destructive actions or external publication.
