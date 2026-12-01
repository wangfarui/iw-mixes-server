-- 发布 iw-external 前执行。历史默认身份由应用在取得原值后按现有身份键补齐。
set @identity_value_ddl = if(
 (select count(*) from information_schema.columns where table_schema=database()
  and table_name='external_zhaogang_code_identity' and column_name='identity_value')=0,
 'alter table external_zhaogang_code_identity add column identity_value text null comment ''用于团队身份映射展示的原始作者名或邮箱'' after author_name',
 'select 1');
prepare identity_value_stmt from @identity_value_ddl;
execute identity_value_stmt;
deallocate prepare identity_value_stmt;
