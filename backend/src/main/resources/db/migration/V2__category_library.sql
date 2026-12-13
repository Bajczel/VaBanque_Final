-- Category library: standalone categories that can be copied into any board.
-- Questions have no points: the order is the difficulty, the board's round sets the points.

create table library_category (
    id          uuid primary key,
    title       varchar(80)   not null,
    description varchar(1000),
    version     bigint        not null,
    created_at  timestamp with time zone not null,
    updated_at  timestamp with time zone not null
);

create table library_question (
    id           uuid primary key,
    category_id  uuid          not null references library_category (id) on delete cascade,
    position     integer       not null,
    prompt       varchar(500)  not null,
    answer       varchar(200)  not null,
    -- JSON array of other accepted answers
    alternatives varchar(4000) not null,
    media_url    varchar(500),
    constraint uq_library_question_position unique (category_id, position)
);

create index ix_library_question_category on library_question (category_id);
create index ix_library_category_updated on library_category (updated_at);
