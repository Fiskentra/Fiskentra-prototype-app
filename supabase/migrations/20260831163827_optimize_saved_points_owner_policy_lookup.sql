-- Evaluate request.headers once per statement instead of once per row.
-- This keeps the existing anonymous device ownership rule unchanged.
--
-- Both policies were created outside the migration history (in production
-- before migrations were tracked), so a fresh database such as a Supabase
-- preview branch does not have them. Alter each one only when it exists;
-- production, where this migration was already applied, is unaffected.
do $$
declare
  owner_check constant text := $check$
    device_id = nullif(
      (
        coalesce(
          nullif((select current_setting('request.headers', true)), ''),
          '{}'
        )::json ->> 'x-device-id'
      ),
      ''
    )
  $check$;
  policy_name text;
begin
  foreach policy_name in array array[
    'Prototype clients can read own saved points for delete',
    'Prototype clients can delete saved points'
  ] loop
    if exists (
      select 1
      from pg_policies
      where schemaname = 'public'
        and tablename = 'saved_points'
        and policyname = policy_name
    ) then
      execute format(
        'alter policy %I on public.saved_points using (%s)',
        policy_name,
        owner_check
      );
    end if;
  end loop;
end
$$;
