-- Boards edited in the board editor. Portable SQL: runs on PostgreSQL and on H2 (PostgreSQL mode) in tests.

create table board (
    id          uuid primary key,
    title       varchar(120)  not null,
    description varchar(1000),
    version     bigint        not null,
    created_at  timestamp with time zone not null,
    updated_at  timestamp with time zone not null
);

create table board_category (
    id         uuid primary key,
    board_id   uuid        not null references board (id) on delete cascade,
    round_type varchar(10) not null,
    position   integer     not null,
    title      varchar(80) not null,
    constraint uq_board_category_position unique (board_id, round_type, position)
);

create table board_question (
    id           uuid primary key,
    category_id  uuid          not null references board_category (id) on delete cascade,
    position     integer       not null,
    points       integer       not null,
    prompt       varchar(500)  not null,
    answer       varchar(200)  not null,
    -- JSON array of other accepted answers
    alternatives varchar(4000) not null,
    media_url    varchar(500),
    constraint uq_board_question_position unique (category_id, position)
);

create index ix_board_category_board on board_category (board_id);
create index ix_board_question_category on board_question (category_id);
