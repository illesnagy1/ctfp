-- Scoring moves from flags to challenges: a flag is only an accepted answer. Existing values aren't carried over.
ALTER TABLE challenge ADD base_value INT DEFAULT 0 NOT NULL;
ALTER TABLE challenge ALTER COLUMN base_value DROP DEFAULT;
ALTER TABLE challenge ADD decay_value INT NULL;
ALTER TABLE challenge ADD min_value INT NULL;
ALTER TABLE challenge ADD decay_fun VARCHAR(50) DEFAULT 'static' NOT NULL;
ALTER TABLE flag DROP COLUMN base_value, DROP COLUMN decay_value, DROP COLUMN min_value, DROP COLUMN decay_fun;
-- Flags were all regular expressions so far; new ones default to a literal match.
ALTER TABLE flag ADD is_regex BOOLEAN DEFAULT TRUE NOT NULL;
ALTER TABLE flag ALTER COLUMN is_regex SET DEFAULT FALSE;
