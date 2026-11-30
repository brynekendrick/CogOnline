-- Run this in Supabase > SQL Editor
create table if not exists public.users (
    id            bigserial primary key,
    first_name    varchar(100) not null,
    middle_name   varchar(100),
    last_name     varchar(100) not null,
    username      varchar(50)  not null,
    email         varchar(255) not null,
    phone         varchar(20)  not null,
    dob           date         not null,
    civil_status  varchar(20)  not null default 'Single',
    street        varchar(255) not null,
    purok         varchar(100) not null,
    barangay      varchar(100) not null,
    city          varchar(100) not null,
    province      varchar(100) not null,
    postal_code   varchar(20)  not null,
    password_hash varchar(100) not null,
    role          varchar(20)  not null default 'RESIDENT',  -- RESIDENT | ADMIN
    active        boolean      not null default false,       -- false = pending verification
    created_at    timestamptz  not null default now(),
    updated_at    timestamptz  not null default now()
);

-- Safe migration for existing Increment 1 databases
alter table public.users add column if not exists updated_at timestamptz not null default now();

create unique index if not exists users_username_uq on public.users (lower(username));
create unique index if not exists users_email_uq    on public.users (lower(email));
create unique index if not exists users_phone_uq    on public.users (phone);

-- Block Supabase's public REST API from reading this table.
-- The Java backend connects as the postgres role, which bypasses RLS.
alter table public.users enable row level security;

-- Password reset tokens (Increment 2)
create table if not exists public.password_reset_tokens (
    id          bigserial    primary key,
    user_id     bigint       not null references public.users(id) on delete cascade,
    token_hash  varchar(64)  not null unique,
    expires_at  timestamptz  not null,
    used        boolean      not null default false,
    used_at     timestamptz,
    created_at  timestamptz  not null default now()
);

create index if not exists idx_prt_user_id    on public.password_reset_tokens (user_id);
create index if not exists idx_prt_expires_at on public.password_reset_tokens (expires_at);

alter table public.password_reset_tokens enable row level security;

-- After registering, activate an account / make an admin manually:
-- update public.users set active = true where username = 'juandelacruz';
-- update public.users set active = true, role = 'ADMIN' where username = 'youradmin';


-- =====================================================================
-- Increment 3: certificate requests (SRS Feature 2) + fees (FR3.1)
-- Run this block in Supabase > SQL Editor. Safe to run more than once.
-- =====================================================================
create table if not exists public.document_types (
    id           bigserial primary key,
    name         varchar(100)  not null unique,
    fee          numeric(10,2) not null default 0 check (fee >= 0),
    requirements varchar(1000)
);

-- Placeholder fees: the admin sets the real ones on the Certificate fees page.
insert into public.document_types (name, fee, requirements) values
    ('Barangay Clearance',       50.00, 'Valid ID; proof of residency in Barangay Cogon'),
    ('Certificate of Indigency',  0.00, 'Valid ID; proof of household income, if available'),
    ('Certificate of Residency', 30.00, 'Valid ID; proof of address')
on conflict (name) do nothing;

create table if not exists public.document_requests (
    id             bigserial primary key,
    user_id        bigint       not null references public.users(id),
    type_id        bigint       not null references public.document_types(id),
    reference_no   varchar(40)  not null unique,
    purpose        varchar(255) not null,
    status         varchar(30)  not null default 'SUBMITTED'
                   check (status in ('SUBMITTED','UNDER_REVIEW','APPROVED','REJECTED','READY_FOR_PICKUP')),
    remarks        varchar(500),
    payment_status varchar(20)  not null default 'UNPAID'
                   check (payment_status in ('NOT_REQUIRED','UNPAID','PAID')),
    payment_method       varchar(30),   -- GCASH | MAYA | BANK_TRANSFER | CASH
    payment_reference_no varchar(60),   -- receipt / reference number given by the resident
    paid_at              timestamptz,   -- when the resident submitted the payment details
    created_at     timestamptz  not null default now(),
    updated_at     timestamptz  not null default now()
);

-- Payment details for a request (FR3.2). Safe migration for databases created before payments were added.
alter table public.document_requests add column if not exists payment_method       varchar(30);
alter table public.document_requests add column if not exists payment_reference_no varchar(60);
alter table public.document_requests add column if not exists paid_at              timestamptz;

create index if not exists idx_document_requests_user   on public.document_requests (user_id);
create index if not exists idx_document_requests_status on public.document_requests (status);

-- One open request per resident per certificate type (also protects against double-clicks).
create unique index if not exists document_requests_active_uq
    on public.document_requests (user_id, type_id)
    where status in ('SUBMITTED','UNDER_REVIEW','APPROVED');

create table if not exists public.request_status_history (
    id         bigserial primary key,
    request_id bigint      not null references public.document_requests(id) on delete cascade,
    old_status varchar(30),
    new_status varchar(30) not null,
    remarks    varchar(500),
    changed_by bigint      not null references public.users(id),
    changed_at timestamptz not null default now()
);

create index if not exists idx_request_history_request on public.request_status_history (request_id);

alter table public.document_types         enable row level security;
alter table public.document_requests      enable row level security;
alter table public.request_status_history enable row level security;
