create table if not exists external_zhaogang_iteration_ignore_task_type_project
(
    coding_team_id bigint not null comment 'CODING 团队 ID',
    project_name varchar(128) collate utf8mb4_bin not null comment 'CODING 项目编号',
    primary key (coding_team_id, project_name)
) engine = InnoDB default charset = utf8mb4 comment '迭代录入忽略子工作项任务类型的 CODING 项目';
