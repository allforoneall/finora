-- One encrypted JSON document per user: holdings, purchase lots and the figures the AI advisor plans with.
create table portfolio (
    user_id    bigint    primary key references app_user (id) on delete cascade,
    data       text      not null,
    updated_at timestamp not null
);
