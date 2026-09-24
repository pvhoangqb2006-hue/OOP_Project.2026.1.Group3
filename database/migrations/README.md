# Database Migrations

Store ordered, immutable schema migrations in this directory.

Each migration should:

- Have a unique version and descriptive name.
- Apply cleanly to an empty database.
- Preserve data integrity through constraints and indexes.
- Be tested before being merged.

Do not edit a migration after it has been released; add a new migration instead.
