ALTER TABLE `notification`
    ADD CONSTRAINT `uk_notification_user_type_target`
        UNIQUE (`user_id`, `type`, `target_type`, `target_id`);
