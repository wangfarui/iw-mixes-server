-- 依赖 iw-external-migrate-20261201-iteration-task-type-projects.sql。
set @iteration_project_alias_ddl = if(
    exists(select 1 from information_schema.columns where table_schema = database()
           and table_name = 'external_zhaogang_iteration_ignore_task_type_project' and column_name = 'project_alias'),
    'select 1',
    'alter table external_zhaogang_iteration_ignore_task_type_project add column project_alias varchar(128) null comment ''管理员填写的项目别名'''
);
prepare iteration_project_alias_stmt from @iteration_project_alias_ddl;
execute iteration_project_alias_stmt;
deallocate prepare iteration_project_alias_stmt;
