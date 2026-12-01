
drop table if exists bookings cascade;
drop table if exists showtimes cascade;
drop table if exists customers cascade;
drop table if exists rooms cascade;
drop table if exists movies cascade;

create table movies (
    id bigint auto_increment primary key,
    title varchar(150) not null,
    genre varchar(20) not null,
    duration_min int not null,
    age_rating varchar(5) not null,
    release_date date not null
);

create table rooms (
    id bigint auto_increment primary key,
    name varchar(50) not null unique,
    total_seats int not null
);

create table showtimes (
    id bigint auto_increment primary key,
    movie_id bigint not null,
    room_id bigint not null,
    start_time timestamp not null,
    price bigint not null,
    available_seats int not null,
    constraint ck_showtimes_available_seats check (available_seats >= 0),
    constraint fk_showtimes_movie foreign key (movie_id) references movies (id),
    constraint fk_showtimes_room  foreign key (room_id)  references rooms (id)
);

create table customers (
    id bigint auto_increment primary key,
    full_name varchar(100) not null,
    email varchar(150) not null unique,
    phone varchar(15),
    member_level varchar(10) not null default 'STANDARD',
    created_at timestamp not null default current_timestamp
);

create table bookings (
    id bigint auto_increment primary key,
    customer_id bigint not null,
    showtime_id bigint not null,
    quantity int not null,
    total_amount bigint not null,
    status varchar(10) not null,
    payment_ref varchar(50),
    created_at timestamp not null default current_timestamp,
    constraint fk_bookings_customer foreign key (customer_id) references customers (id),
    constraint fk_bookings_showtime foreign key (showtime_id) references showtimes (id)
);
