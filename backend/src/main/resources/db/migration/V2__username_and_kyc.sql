alter table app_user add column username varchar(50);
update app_user set username = concat('user', id) where username is null;
alter table app_user alter column username set not null;
alter table app_user add constraint uq_app_user_username unique (username);
alter table app_user alter column email drop not null;

alter table app_user add column date_of_birth date;
alter table app_user add column phone varchar(10);
alter table app_user add column pan_encrypted varchar(200);
alter table app_user add column masked_pan varchar(10);
alter table app_user add column aadhaar_last4 varchar(4);
alter table app_user add column address_line1 varchar(200);
alter table app_user add column address_line2 varchar(200);
alter table app_user add column city varchar(100);
alter table app_user add column state varchar(100);
alter table app_user add column pincode varchar(6);
alter table app_user add column kyc_status varchar(20) default 'PENDING' not null;
alter table app_user add column kyc_note varchar(300);
alter table app_user add column kyc_updated_at timestamp;
