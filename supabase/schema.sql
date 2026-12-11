-- Finora Supabase schema
-- Run this file once in Supabase Dashboard -> SQL Editor.
-- All financial rows are scoped to auth.uid() and protected by RLS.

create table if not exists public.profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  display_name text not null default 'Finora User',
  email text,
  photo_url text,
  primary_currency text not null default 'USD',
  language text not null default 'en',
  theme_mode text not null default 'SYSTEM',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.accounts (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  name text not null,
  type text not null default 'CASH',
  currency text not null default 'USD',
  initial_balance double precision not null default 0,
  current_balance double precision not null default 0,
  color_hex text not null default '#16A879',
  icon_name text not null default 'wallet',
  archived boolean not null default false,
  deleted boolean not null default false,
  created_at_epoch bigint not null default 0,
  updated_at_epoch bigint not null default 0,
  primary key (user_id, id)
);

create table if not exists public.categories (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  name text not null,
  type text not null default 'EXPENSE',
  icon_name text not null default 'category',
  color_hex text not null default '#14243A',
  default_category boolean not null default false,
  deleted boolean not null default false,
  created_at_epoch bigint not null default 0,
  updated_at_epoch bigint not null default 0,
  primary key (user_id, id)
);

create table if not exists public.transactions (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  type text not null default 'EXPENSE',
  amount double precision not null default 0,
  currency text not null default 'USD',
  exchange_rate_to_primary double precision not null default 1,
  primary_amount double precision not null default 0,
  account_id text not null,
  to_account_id text,
  category_id text not null,
  description text not null default '',
  notes text,
  payment_method text not null default 'Cash',
  receipt_uri text,
  transaction_date_epoch bigint not null default 0,
  recurring_instance boolean not null default false,
  recurring_rule_id text,
  deleted boolean not null default false,
  created_at_epoch bigint not null default 0,
  updated_at_epoch bigint not null default 0,
  primary key (user_id, id)
);

create table if not exists public.budgets (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  name text not null,
  category_id text,
  limit_amount double precision not null default 0,
  currency text not null default 'USD',
  period text not null default 'MONTHLY',
  start_date_epoch bigint not null default 0,
  end_date_epoch bigint not null default 0,
  alert75 boolean not null default true,
  alert90 boolean not null default true,
  alert100 boolean not null default true,
  custom_threshold_percent integer not null default 80,
  deleted boolean not null default false,
  created_at_epoch bigint not null default 0,
  updated_at_epoch bigint not null default 0,
  primary key (user_id, id)
);

create table if not exists public.savings_goals (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  name text not null,
  target_amount double precision not null default 0,
  current_amount double precision not null default 0,
  currency text not null default 'USD',
  target_date_epoch bigint not null default 0,
  source_account_id text,
  icon_name text not null default 'savings',
  color_hex text not null default '#16A879',
  completed boolean not null default false,
  deleted boolean not null default false,
  created_at_epoch bigint not null default 0,
  updated_at_epoch bigint not null default 0,
  primary key (user_id, id)
);

create table if not exists public.savings_contributions (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  goal_id text not null,
  account_id text not null,
  amount double precision not null default 0,
  type text not null default 'DEPOSIT',
  note text,
  date_epoch bigint not null default 0,
  deleted boolean not null default false,
  created_at_epoch bigint not null default 0,
  updated_at_epoch bigint not null default 0,
  primary key (user_id, id)
);

create table if not exists public.recurring_rules (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  title text not null,
  type text not null default 'EXPENSE',
  amount double precision not null default 0,
  currency text not null default 'USD',
  account_id text not null,
  category_id text not null,
  frequency text not null default 'MONTHLY',
  interval_days integer not null default 30,
  start_date_epoch bigint not null default 0,
  end_date_epoch bigint,
  next_due_date_epoch bigint not null default 0,
  last_processed_date_epoch bigint,
  reminder_enabled boolean not null default true,
  active boolean not null default true,
  deleted boolean not null default false,
  created_at_epoch bigint not null default 0,
  updated_at_epoch bigint not null default 0,
  primary key (user_id, id)
);

create table if not exists public.debts (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  person_name text not null,
  type text not null default 'LENT',
  total_amount double precision not null default 0,
  paid_amount double precision not null default 0,
  currency text not null default 'USD',
  account_id text not null,
  due_date_epoch bigint not null default 0,
  note text,
  reminder_enabled boolean not null default true,
  settled boolean not null default false,
  deleted boolean not null default false,
  created_at_epoch bigint not null default 0,
  updated_at_epoch bigint not null default 0,
  primary key (user_id, id)
);

create table if not exists public.debt_payments (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  debt_id text not null,
  account_id text not null,
  amount double precision not null default 0,
  date_epoch bigint not null default 0,
  note text,
  deleted boolean not null default false,
  created_at_epoch bigint not null default 0,
  updated_at_epoch bigint not null default 0,
  primary key (user_id, id)
);

create index if not exists accounts_user_updated_idx on public.accounts(user_id, updated_at_epoch);
create index if not exists categories_user_updated_idx on public.categories(user_id, updated_at_epoch);
create index if not exists transactions_user_date_idx on public.transactions(user_id, transaction_date_epoch desc);
create index if not exists budgets_user_updated_idx on public.budgets(user_id, updated_at_epoch);
create index if not exists savings_goals_user_updated_idx on public.savings_goals(user_id, updated_at_epoch);
create index if not exists savings_contributions_user_date_idx on public.savings_contributions(user_id, date_epoch desc);
create index if not exists recurring_rules_user_due_idx on public.recurring_rules(user_id, next_due_date_epoch);
create index if not exists debts_user_due_idx on public.debts(user_id, due_date_epoch);
create index if not exists debt_payments_user_date_idx on public.debt_payments(user_id, date_epoch desc);

-- Enable row-level security and restrict every table to its authenticated owner.
do $$
declare
  table_name text;
begin
  foreach table_name in array array[
    'profiles', 'accounts', 'categories', 'transactions', 'budgets',
    'savings_goals', 'savings_contributions', 'recurring_rules', 'debts', 'debt_payments'
  ]
  loop
    execute format('alter table public.%I enable row level security', table_name);
    execute format('drop policy if exists %I on public.%I', table_name || '_owner_all', table_name);
    execute format(
      'create policy %I on public.%I for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid())',
      table_name || '_owner_all', table_name
    );
  end loop;
end $$;

grant select, insert, update, delete on
  public.profiles, public.accounts, public.categories, public.transactions,
  public.budgets, public.savings_goals, public.savings_contributions,
  public.recurring_rules, public.debts, public.debt_payments
to authenticated;
