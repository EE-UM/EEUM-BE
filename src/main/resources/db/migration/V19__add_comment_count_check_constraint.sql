ALTER TABLE comment_count
    ADD CONSTRAINT chk_comment_count_range
        CHECK (comment_count >= 0 AND comment_count <= comment_count_limit);