# Application Resources

Runtime resources for the Java backend belong in this directory.

Expected contents include:

- Spring configuration files such as `application.yml`.
- Message bundles and validation messages.
- Static configuration templates required at runtime.
- Database migrations only when the project decides to load them directly from the classpath.

Do not commit credentials, private keys, machine-specific paths, datasets, or packaged recommendation artifacts here.
