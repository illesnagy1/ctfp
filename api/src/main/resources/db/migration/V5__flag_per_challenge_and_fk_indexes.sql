-- A flag only has to be unique within its challenge; two challenges may accept the same answer.
ALTER TABLE flag DROP CONSTRAINT flag_pattern_unique;
ALTER TABLE flag ADD CONSTRAINT uq_flag_challenge_pattern UNIQUE (challenge_id, pattern);
-- Foreign keys the services filter on, which no other index leads with.
CREATE INDEX idx_submission_challenge ON submission (challenge_id);
CREATE INDEX idx_submission_team ON submission (team_id);
CREATE INDEX idx_user_code ON "User" (code_id);
CREATE INDEX idx_hint_challenge ON hint (challenge_id);
CREATE INDEX idx_teammember_user ON teammember (user_id);
CREATE INDEX idx_hintunlock_user ON hintunlock (user_id);
CREATE INDEX idx_passwordresettoken_user ON passwordresettoken (user_id);
