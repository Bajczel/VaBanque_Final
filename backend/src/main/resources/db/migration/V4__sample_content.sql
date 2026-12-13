-- Sample boards and categories are installed once into the account named in vabanque.samples.owner.
-- Each installed item (and each one-off cleanup) is recorded here, so it is not repeated after the
-- owner deletes or renames it.
create table sample_content (
    name        varchar(200) primary key,
    done_at     timestamp with time zone not null
);
