alter table invoice add column loan_sanctioned_on date;
alter table invoice add column repair_loan boolean not null default false;
alter table invoice add column severe_disability boolean not null default false;
