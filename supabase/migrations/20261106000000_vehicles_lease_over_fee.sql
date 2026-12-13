-- 약정거리 대응 가이드: 약정 초과 시 km당 요금(원). 모르면 비워 둔다.
alter table vehicles add column if not exists lease_over_fee_won integer
  check (lease_over_fee_won is null or lease_over_fee_won >= 0);
