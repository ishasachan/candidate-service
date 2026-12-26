-- Optional sample candidates. Safe to run twice: existing emails are skipped.
WITH people (full_name, email, title, years, status, applied_at, skills) AS (VALUES
  ('Jon Snow',     'jon.snow@example.com',     'Backend Engineer',  5,  'INTERVIEWING', '2024-01-06 12:06Z'::timestamptz, 'java,sql,aws'),
  ('Walter White', 'walter.white@example.com', 'Data Scientist',    12, 'HIRED',        '2024-01-06 12:05Z', 'python,sql'),
  ('Arya Stark',   'arya.stark@example.com',   'Security Engineer', 4,  'SCREENING',    '2024-01-06 12:04Z', 'java,python,docker'),
  ('Robb Specter', 'robb.specter@example.com', 'Product Manager',   8,  'INTERVIEWING', '2024-01-06 12:03Z', 'sql,figma'),
  ('Rachel Litt',  'rachel.litt@example.com',  'Product Designer',  6,  'OFFERED',      '2024-01-06 12:02Z', 'figma,react'),
  ('Andy Stone',   'andy.stone@example.com',   'Frontend Engineer', 2,  'REJECTED',     '2024-01-06 12:01Z', 'react,javascript')
), inserted AS (
  INSERT INTO candidates (id, full_name, email, location, current_title, years_of_experience, status,
                          version, created_at, updated_at)
  SELECT gen_random_uuid(), full_name, email, 'NYC,USA', title, years, status, 0, applied_at, applied_at FROM people
  ON CONFLICT (email) DO NOTHING
  RETURNING id, email
)
INSERT INTO candidate_skills (candidate_id, skill)
SELECT id, unnest(string_to_array(skills, ',')) FROM inserted JOIN people USING (email);
