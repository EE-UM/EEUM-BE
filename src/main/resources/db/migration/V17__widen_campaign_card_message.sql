-- 연말 프로모션 카드 한 줄을 50자에서 70자로 늘린다 (기획 요청)
ALTER TABLE `campaign_card`
    MODIFY `message` varchar(70) NOT NULL;
