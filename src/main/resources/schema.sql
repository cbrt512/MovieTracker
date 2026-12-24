-- Names that differ only in upper and lower case count as equal. JPA has no annotation for an index on an expression.
-- upper(): the same function that the IgnoreCase methods of the repositories use.
CREATE UNIQUE INDEX IF NOT EXISTS genres_name_ignore_case ON genres (upper(name));
CREATE UNIQUE INDEX IF NOT EXISTS genres_tmdb_name_ignore_case ON genres (upper(tmdb_name));
CREATE UNIQUE INDEX IF NOT EXISTS users_display_name_ignore_case ON users (upper(display_name));
