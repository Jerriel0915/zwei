create table if not exists zw_iot_rule_draft
(
    draft_id    bigint       not null auto_increment,
    rule_id     bigint       not null,
    draft_json  longtext     not null,
    create_by   varchar(64)  null,
    create_time datetime     null,
    update_by   varchar(64)  null,
    update_time datetime     null,
    primary key (draft_id),
    unique key uk_rule_id (rule_id)
);

