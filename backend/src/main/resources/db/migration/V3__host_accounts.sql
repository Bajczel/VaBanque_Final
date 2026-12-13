-- Host accounts. Boards and library categories belong to a host; rows created before accounts
-- existed have no owner and are taken over by the first registered host.

create table app_user (
    id            uuid primary key,
    username      varchar(30)  not null,
    -- lower-case username: unique regardless of letter case
    username_key  varchar(30)  not null,
    password_hash varchar(100) not null,
    created_at    timestamp with time zone not null,
    constraint uq_app_user_username unique (username_key)
);

alter table board add column owner_id uuid references app_user (id) on delete cascade;
alter table library_category add column owner_id uuid references app_user (id) on delete cascade;
create index ix_board_owner on board (owner_id);
create index ix_library_category_owner on library_category (owner_id);

-- Spring Session JDBC (login sessions), schema from spring-session-jdbc for PostgreSQL.
create table spring_session (
    primary_id            char(36)     not null,
    session_id            char(36)     not null,
    creation_time         bigint       not null,
    last_access_time      bigint       not null,
    max_inactive_interval int          not null,
    expiry_time           bigint       not null,
    principal_name        varchar(100),
    constraint spring_session_pk primary key (primary_id)
);
create unique index spring_session_ix1 on spring_session (session_id);
create index spring_session_ix2 on spring_session (expiry_time);
create index spring_session_ix3 on spring_session (principal_name);

create table spring_session_attributes (
    session_primary_id char(36)     not null,
    attribute_name     varchar(200) not null,
    attribute_bytes    bytea        not null,
    constraint spring_session_attributes_pk primary key (session_primary_id, attribute_name),
    constraint spring_session_attributes_fk foreign key (session_primary_id)
        references spring_session (primary_id) on delete cascade
);
