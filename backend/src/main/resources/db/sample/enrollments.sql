-- The sample center data of the enrollments module (DEV-1, DEV-2): who studies on which track. Runs after users.sql
-- and tracks.sql and refers to users by email. Times are relative to the start, and so are the start dates.
--
-- Fixed ids by kind, with the number in the last group:
--   enrollments  00000000-0000-4000-9000-...   1 to 99
--   audit_log    00000000-0000-4000-9<k>00-... 9100 the entry about the track and 9200 the entry about the student,
--                                              with the number of the enrollment; 9300, 9400 and 9500 a mentor
--                                              assigned, 9600, 9700 and 9800 a mentor removed, about the track, the
--                                              student and the mentor in this order, with the number of the mentor
--                                              assignment; 9a00 a cohort created and 9b00 a cohort deleted, with
--                                              the number of the cohort; 9c00 and 9d00 a change of an enrollment's
--                                              cohort, about the track and the student, with the number of the change;
--                                              9e00 and 9f00 a mentor of a cohort assigned, 9e01 and 9f01 removed,
--                                              about the track and the mentor, with the number of the assignment;
--                                              9101 and 9201 an enrollment ended, 9102 and 9202 returned, about the
--                                              track and the student, with the number of the enrollment; 9103 the
--                                              end in the history of each mentor it names, with the number of the
--                                              enrollment times 100 plus the mentor's place in the end's list; the
--                                              student's access that followed (ENR-18), with the number of the
--                                              enrollment: 9203 and 9204 the roles and the status after an end, 9205
--                                              and 9206 after a return, 9207 and 9208 after an enrollment; 9104 a
--                                              student's first sign-in in the track's history, with the number of
--                                              the enrollment
--   cohorts      00000000-0000-4000-9900-...   1 to 99
--
-- Every enrollment is one the application could have recorded: the student was active with the student role, the
-- track active and the one who enrolled an administrator or then a coordinator of the track; a student has one
-- active enrollment at a time, and no track with an active one was archived afterwards, so DevOps (archived and
-- restored before), Frontend Development and the enrollments all agree. Software Engineering has more than one page;
-- Quality Assurance holds the Student persona, Ruby Hughes since disabled and Helen Park, who lost the student role
-- when she came back as a mentor; QA Automation has one student and no coordinator to contact; DevOps has none. James
-- Porter, Mason Ward and the students who joined in the last two weeks are the candidates, and so are the former
-- students Henry Ellis, Rosa Delgado, Owen Fisher and Julia Webb, disabled by the end of their study (ENR-18), and
-- Lily Barnes, disabled by hers and enabled again by an administrator (users.sql), active without roles. Ended
-- enrollments of each outcome are among them: the Student persona has an ended one on Frontend Development besides her
-- active one,
-- on which she was enrolled again, and Henry Ellis has only an ended one.
--
-- The cohorts (COH). Software Engineering has four: Intake A and Intake B with students, the Evening Intake whose only
-- enrollment has ended, and Intake C starting in about seven weeks, still empty; a misspelled Intake B was deleted at
-- once; Marcus Lane, Nadia Rahman, Sienna Holt and the students enrolled before they signed in are in no cohort. Frontend
-- Development keeps the empty cohort it had planned before it was closed. Quality Assurance and the other tracks have
-- none. A cohort was created by a coordinator of its track at that moment.
with sample (n, track, name, start_ago, created_ago, created_by, deleted_ago, deleted_by) as (
    values (1, 1, 'Intake A', interval '140 days', interval '139 days', 'coordinator@mentorhub.local',
            null::interval, null),
           (2, 1, 'Intkae B', interval '35 days', interval '40 days', 'sarah.lopez@mentorhub.local',
            interval '40 days' - interval '2 minutes', 'sarah.lopez@mentorhub.local'),
           (3, 1, 'Intake B', interval '35 days', interval '40 days' - interval '3 minutes',
            'sarah.lopez@mentorhub.local', null, null),
           (4, 1, 'Intake C', interval '-48 days', interval '5 days', 'coordinator@mentorhub.local', null, null),
           (5, 4, 'Intake A', interval '60 days', interval '120 days', 'sarah.lopez@mentorhub.local', null,
            null),
           (6, 1, 'Evening Intake', interval '140 days', interval '145 days', 'sarah.lopez@mentorhub.local', null,
            null)),
     cohort as (
         select s.n,
                ('00000000-0000-4000-9900-' || lpad(s.n::text, 12, '0'))::uuid as id,
                ('00000000-0000-4000-f000-' || lpad(s.track::text, 12, '0'))::uuid as track_id,
                s.name,
                (now() - s.start_ago)::date                                    as start_date,
                now() - s.created_ago                                          as created_at,
                created_by.id                                                  as created_by,
                now() - s.deleted_ago                                          as deleted_at,
                deleted_by.id                                                  as deleted_by
         from sample s
                  join users created_by on created_by.email = s.created_by
                  left join users deleted_by on deleted_by.email = s.deleted_by),
     inserted as (
         insert into cohorts (id, track_id, name, start_date, created_at)
             select id, track_id, name, start_date, created_at
             from cohort
             where deleted_at is null)
insert
into audit_log (id, occurred_at, actor_user_id, action, subject_type, subject_id, details)
select ('00000000-0000-4000-9' || case when e.deleted then 'b' else 'a' end || '00-' || lpad(c.n::text, 12, '0'))::uuid,
       case when e.deleted then c.deleted_at else c.created_at end,
       case when e.deleted then c.deleted_by else c.created_by end,
       case when e.deleted then 'TRACK_COHORT_DELETED' else 'TRACK_COHORT_CREATED' end,
       'TRACK',
       c.track_id,
       jsonb_build_object('cohort', jsonb_build_object('id', c.id, 'name', c.name),
                          'startDate', to_char(c.start_date, 'YYYY-MM-DD'))
from cohort c
         cross join (values (false), (true)) as e (deleted)
where not e.deleted or c.deleted_at is not null;

-- Intake B of Software Engineering was enrolled into its cohort; Intake A was put into its cohort only after it had
-- started (below).
with sample (n, track, student, enrolled_by, enrolled_ago, start_ago) as (
    -- Intake A of Software Engineering; Marcus Lane and Nadia Rahman joined late.
    values (1, 1, 'liam.carter@example.com', 'coordinator@mentorhub.local', interval '144 days', interval '140 days'),
           (2, 1, 'emma.miller@example.com', 'coordinator@mentorhub.local', interval '144 days', interval '140 days'),
           (3, 1, 'noah.bennett@example.com', 'coordinator@mentorhub.local', interval '144 days', interval '140 days'),
           (4, 1, 'ethan.reed@example.com', 'sarah.lopez@mentorhub.local', interval '144 days', interval '140 days'),
           (5, 1, 'lucas.price@example.com', 'sarah.lopez@mentorhub.local', interval '143 days', interval '140 days'),
           (6, 1, 'lily.barnes@example.com', 'coordinator@mentorhub.local', interval '143 days', interval '140 days'),
           (7, 1, 'amelia.clarke@example.com', 'coordinator@mentorhub.local', interval '143 days',
            interval '140 days'),
           (8, 1, 'benjamin.hart@example.com', 'coordinator@mentorhub.local', interval '143 days', interval '140 days'),
           (9, 1, 'charlotte.dunn@example.com', 'sarah.lopez@mentorhub.local', interval '143 days',
            interval '140 days'),
           (10, 1, 'diego.ortiz@example.com', 'sarah.lopez@mentorhub.local', interval '143 days', interval '140 days'),
           (11, 1, 'eleanor.shaw@example.com', 'admin@mentorhub.local', interval '142 days', interval '140 days'),
           (12, 1, 'felix.romero@example.com', 'coordinator@mentorhub.local', interval '142 days', interval '140 days'),
           (13, 1, 'hannah.pierce@example.com', 'coordinator@mentorhub.local', interval '142 days',
            interval '140 days'),
           (14, 1, 'isaac.moreno@example.com', 'coordinator@mentorhub.local', interval '142 days', interval '140 days'),
           (15, 1, 'julia.webb@example.com', 'sarah.lopez@mentorhub.local', interval '142 days', interval '140 days'),
           (16, 1, 'kai.sullivan@example.com', 'sarah.lopez@mentorhub.local', interval '142 days', interval '140 days'),
           (17, 1, 'leah.fleming@example.com', 'coordinator@mentorhub.local', interval '142 days', interval '140 days'),
           (18, 1, 'marcus.lane@example.com', 'coordinator@mentorhub.local', interval '138 days', interval '138 days'),
           (19, 1, 'nadia.rahman@example.com', 'coordinator@mentorhub.local', interval '138 days', interval '138 days'),
           -- Intake B of Software Engineering; Sienna Holt was enrolled after it had started.
           (20, 1, 'ava.collins@example.com', 'coordinator@mentorhub.local', interval '37 days', interval '35 days'),
           (21, 1, 'chloe.turner@example.com', 'coordinator@mentorhub.local', interval '37 days', interval '35 days'),
           (22, 1, 'n.shah@example.com', 'sarah.lopez@mentorhub.local', interval '37 days', interval '35 days'),
           (23, 1, 'zoe.palmer@example.com', 'coordinator@mentorhub.local', interval '37 days', interval '35 days'),
           (24, 1, 'oliver.quinn@example.com', 'coordinator@mentorhub.local', interval '37 days', interval '35 days'),
           (25, 1, 'penelope.ross@example.com', 'sarah.lopez@mentorhub.local', interval '36 days', interval '35 days'),
           (26, 1, 'rafael.santos@example.com', 'coordinator@mentorhub.local', interval '36 days', interval '35 days'),
           (27, 1, 'sienna.holt@example.com', 'admin.mentor@mentorhub.local', interval '30 days', interval '35 days'),
           (34, 1, 'alexandra.konstantinopoulou@students.northbridge-training-academy.example.com',
            'coordinator@mentorhub.local', interval '37 days', interval '35 days'),
           -- New students who have not signed in yet, each enrolled a second after Cora created them (users.sql), in
           -- no cohort.
           (39, 1, 'ines.moreau@example.com', 'coordinator@mentorhub.local', interval '5 days' - interval '1 second',
            interval '-9 days'),
           (40, 1, 'theo.brandt@example.com', 'coordinator@mentorhub.local', interval '10 days' - interval '1 second',
            interval '3 days'),
           (41, 1, 'maya.lindqvist@example.com', 'coordinator@mentorhub.local',
            interval '20 days' - interval '1 second', interval '14 days'),
           (42, 1, 'arjun@example.com', 'coordinator@mentorhub.local', interval '2 days' - interval '1 second',
            interval '-9 days'),
           (43, 1, 'lena.vogel@example.com', 'coordinator@mentorhub.local', interval '12 days' - interval '1 second',
            interval '3 days'),
           (44, 1, 'hugo.lefebvre@example.com', 'coordinator@mentorhub.local',
            interval '15 minutes' - interval '1 second', interval '-9 days'),
           (45, 1, 'sana.qureshi@example.com', 'coordinator@mentorhub.local', interval '3 days' - interval '1 second',
            interval '-9 days'),
           (46, 1, 'mateo.rossi@example.com', 'coordinator@mentorhub.local', interval '9 days' - interval '1 second',
            interval '7 days'),
           -- Enrolled before she signed in, like them; her first sign-in is in the track's history (below).
           (47, 1, 'elif.yildiz@example.com', 'coordinator@mentorhub.local', interval '4 days' - interval '1 second',
            interval '2 days'),
           -- Quality Assurance. Helen Park was enrolled before the track had a coordinator.
           (28, 2, 'helen.park@example.com', 'admin@mentorhub.local', interval '260 days', interval '255 days'),
           (29, 2, 'student@mentorhub.local', 'laura.chen@mentorhub.local', interval '141 days', interval '140 days'),
           (30, 2, 'olivia.hayes@example.com',
            'irene.margaret.walsh@qa-faculty.northbridge-training-academy.example.com', interval '147 days',
            interval '140 days'),
           (31, 2, 'ruby.hughes@example.com',
            'irene.margaret.walsh@qa-faculty.northbridge-training-academy.example.com', interval '147 days',
            interval '140 days'),
           (32, 2, 'mia.charlotte.foster@students.northbridge-training-academy.example.com',
            'laura.chen@mentorhub.local', interval '146 days', interval '140 days'),
           -- QA Automation, from a start date a week ahead.
           (33, 5, 'grace.morgan@example.com', 'admin.mentor@mentorhub.local', interval '2 days', interval '-7 days'),
           -- Ended below: Henry Ellis with the first students of Quality Assurance, the Student persona on Frontend
           -- Development before she moved to Quality Assurance, Owen Fisher in the Evening Intake of Software
           -- Engineering, Rosa Delgado on Quality Assurance.
           (35, 2, 'henry.ellis@example.com', 'admin@mentorhub.local', interval '260 days', interval '255 days'),
           (36, 4, 'student@mentorhub.local', 'sarah.lopez@mentorhub.local', interval '149 days', interval '147 days'),
           (37, 1, 'owen.fisher@example.com', 'sarah.lopez@mentorhub.local', interval '144 days', interval '140 days'),
           (38, 2, 'rosa.delgado@example.com',
            'irene.margaret.walsh@qa-faculty.northbridge-training-academy.example.com', interval '147 days',
            interval '140 days')),
     enrolled_into (n, cohort) as (
         values (20, 3), (21, 3), (22, 3), (23, 3), (24, 3), (25, 3), (26, 3), (27, 3), (34, 3), (37, 6)),
     -- The enrollments that have ended (ENR-16), each after every other change of it below, by a coordinator of its
     -- track while the track was active, with an end date not before the start date nor after the day it was
     -- recorded. Lily Barnes was expelled from Intake A, on the day Julia Webb of the same cohort graduated ahead of
     -- it, recorded the day after, so that two ended enrollments of Software Engineering share an end date; Owen
     -- Fisher withdrew from the Evening Intake, whose enrollments have thus all ended; each was disabled by the end
     -- (ENR-18, below; Lily Barnes was enabled again in users.sql). Henry Ellis graduated from
     -- Quality Assurance, recorded two days later, and Rosa Delgado was expelled from it, disabled by the end; the
     -- Student persona withdrew from Frontend Development, before it was
     -- archived, and moved to Quality Assurance.
     ended (n, outcome, end_ago, ended_by, ended_ago) as (
         values (6, 'EXPELLED', interval '51 days', 'coordinator@mentorhub.local', interval '51 days'),
                (15, 'GRADUATED', interval '51 days', 'coordinator@mentorhub.local', interval '50 days'),
                (35, 'GRADUATED', interval '103 days',
                 'irene.margaret.walsh@qa-faculty.northbridge-training-academy.example.com', interval '101 days'),
                (36, 'WITHDRAWN', interval '142 days', 'sarah.lopez@mentorhub.local', interval '142 days'),
                (37, 'WITHDRAWN', interval '71 days', 'sarah.lopez@mentorhub.local', interval '71 days'),
                (38, 'EXPELLED', interval '62 days',
                 'irene.margaret.walsh@qa-faculty.northbridge-training-academy.example.com', interval '62 days'))
insert
into enrollments (id, student_id, track_id, start_date, cohort_id, enrolled_by, created_at, status, end_date, outcome,
                  ended_by, ended_at)
select ('00000000-0000-4000-9000-' || lpad(s.n::text, 12, '0'))::uuid,
       student.id,
       ('00000000-0000-4000-f000-' || lpad(s.track::text, 12, '0'))::uuid,
       (now() - s.start_ago)::date,
       ('00000000-0000-4000-9900-' || lpad(i.cohort::text, 12, '0'))::uuid,
       enrolled_by.id,
       now() - s.enrolled_ago,
       case when e.n is null then 'ACTIVE' else 'ENDED' end,
       (now() - e.end_ago)::date,
       e.outcome,
       ended_by.id,
       now() - e.ended_ago
from sample s
         left join enrolled_into i on i.n = s.n
         left join ended e on e.n = s.n
         left join users ended_by on ended_by.email = e.ended_by
         join users student on student.email = s.student
         join users enrolled_by on enrolled_by.email = s.enrolled_by;

insert into audit_log (id, occurred_at, actor_user_id, action, subject_type, subject_id, details)
select ('00000000-0000-4000-9100-' || right(e.id::text, 12))::uuid,
       e.created_at,
       e.enrolled_by,
       'TRACK_STUDENT_ENROLLED',
       'TRACK',
       e.track_id,
       jsonb_build_object('userId', e.student_id, 'startDate', to_char(e.start_date, 'YYYY-MM-DD'))
           || case when c.id is null then '{}'::jsonb
                   else jsonb_build_object('cohort', jsonb_build_object('id', c.id, 'name', c.name)) end
from enrollments e
         left join cohorts c on c.id = e.cohort_id;

-- The same enrollments in the students' histories, with the track as it was at that moment.
insert into audit_log (id, occurred_at, actor_user_id, action, subject_type, subject_id, details)
select ('00000000-0000-4000-9200-' || right(e.id::text, 12))::uuid,
       e.created_at,
       e.enrolled_by,
       'USER_ENROLLED',
       'USER',
       e.student_id,
       jsonb_build_object('track', jsonb_build_object('id', e.track_id, 'code', track.code, 'name', track.name),
                          'startDate', to_char(e.start_date, 'YYYY-MM-DD'))
           || case when c.id is null then '{}'::jsonb
                   else jsonb_build_object('cohort', jsonb_build_object('id', c.id, 'name', c.name)) end
from enrollments e
         left join cohorts c on c.id = e.cohort_id
         join audit_log created
              on created.subject_type = 'TRACK' and created.subject_id = e.track_id
                  and created.action = 'TRACK_CREATED'
         cross join lateral (
    select coalesce((select c ->> 'newValue'
                     from audit_log u
                              cross join jsonb_array_elements(u.details -> 'changes') c
                     where u.subject_type = 'TRACK' and u.subject_id = e.track_id and u.action = 'TRACK_UPDATED'
                       and c ->> 'field' = 'code' and u.occurred_at < e.created_at
                     order by u.occurred_at desc
                     limit 1), created.details ->> 'code') as code,
           coalesce((select c ->> 'newValue'
                     from audit_log u
                              cross join jsonb_array_elements(u.details -> 'changes') c
                     where u.subject_type = 'TRACK' and u.subject_id = e.track_id and u.action = 'TRACK_UPDATED'
                       and c ->> 'field' = 'name' and u.occurred_at < e.created_at
                     order by u.occurred_at desc
                     limit 1), created.details ->> 'name') as name) track;

-- The mentors of the enrollments (ENR-9 to ENR-12). An assignment is one period in which a user was a mentor of an
-- enrollment: assigned, then removed unless still a mentor. It is numbered in the order of the enrollment, then the
-- mentor's email. Every mentor was assigned while active with the mentor role, after the enrollment, by an
-- administrator or a coordinator of the track at that moment, before the enrollment ended; the end removed the
-- enrollment's mentors (ENR-16, below), so an ended enrollment has none. Mark Mentor leads every active Software
-- Engineering student but Alexandra Konstantinopoulou and the students enrolled before they signed in, of whom he
-- leads Ines Moreau and Arjun, Noah Bennett only through Intake A since his end and return, and three of Quality Assurance, more
-- than one page, among them Zoe Palmer and Ruby Hughes since disabled and Helen Park without the student role; he led
-- Lily Barnes, Julia Webb, Owen Fisher and the Student persona on Frontend Development until their ends, and was
-- removed from Mia Foster. Daniel Kim led Henry Ellis until his end. Alma Admin-Mentor leads four, Milo
-- Mentor-Coordinator none. The
-- Student persona has four mentors and is shown two: Dan Disabled was disabled and Thomas Grant lost the mentor role
-- afterwards, so they are marked on the track page. Paul Becker was disabled afterwards too. On Software Engineering
-- every count of students shows, with the students of the mentors' cohorts (below): Mark Mentor more than a scroll of
-- them, Paul Becker the students of Intake A, Noah Bennett among them, Daniel Kim two with Alexandra Konstantinopoulou
-- and her long email, Konstantin Vasilenko the students of Intake A and two of Intake B with Zoe Palmer since disabled,
-- Thomas Grant two and the rest of Intake A after losing the role. Olivia Hayes had Daniel Kim until he was removed,
-- and has no mentor now, nor do Mia Foster and Grace Morgan.
with assignment (enrollment, mentor, assigned_by, assigned_ago, removed_by, removed_ago) as (
    select e,
           'mentor@mentorhub.local',
           'coordinator@mentorhub.local',
           case when e <= 19 then interval '135 days' else interval '29 days' end,
           null,
           null::interval
    from generate_series(1, 27) e
    union all
    values (1, 'admin.mentor@mentorhub.local', 'admin.mentor@mentorhub.local', interval '100 days', null, null),
           (2, 'daniel.kim@mentorhub.local', 'sarah.lopez@mentorhub.local', interval '120 days', null, null),
           (34, 'daniel.kim@mentorhub.local', 'sarah.lopez@mentorhub.local', interval '29 days', null, null),
           (3, 'paul.becker@mentorhub.local', 'coordinator@mentorhub.local', interval '135 days', null, null),
           (4, 'thomas.grant@example.com', 'coordinator@mentorhub.local', interval '99 days', null, null),
           (5, 'thomas.grant@example.com', 'coordinator@mentorhub.local', interval '99 days', null, null),
           (20, 'sarah.lopez@mentorhub.local', 'coordinator@mentorhub.local', interval '29 days', null, null),
           (21, 'sarah.lopez@mentorhub.local', 'coordinator@mentorhub.local', interval '29 days', null, null),
           (22, 'sarah.lopez@mentorhub.local', 'coordinator@mentorhub.local', interval '29 days', null, null),
           (23, 'sarah.lopez@mentorhub.local', 'coordinator@mentorhub.local', interval '29 days', null, null),
           (24, 'sarah.lopez@mentorhub.local', 'coordinator@mentorhub.local', interval '29 days', null, null),
           (23, 'konstantin.vasilenko@mentoring-staff.northbridge-training-academy.example.com',
            'coordinator@mentorhub.local', interval '28 days', null, null),
           (24, 'konstantin.vasilenko@mentoring-staff.northbridge-training-academy.example.com',
            'coordinator@mentorhub.local', interval '28 days', null, null),
           (25, 'admin.mentor@mentorhub.local', 'admin.mentor@mentorhub.local', interval '28 days', null, null),
           (26, 'admin.mentor@mentorhub.local', 'admin.mentor@mentorhub.local', interval '28 days', null, null),
           (27, 'admin.mentor@mentorhub.local', 'admin.mentor@mentorhub.local', interval '28 days', null, null),
           (28, 'mentor@mentorhub.local', 'laura.chen@mentorhub.local', interval '135 days', null, null),
           (29, 'mentor@mentorhub.local', 'laura.chen@mentorhub.local', interval '135 days', null, null),
           (29, 'disabled@mentorhub.local', 'laura.chen@mentorhub.local', interval '125 days', null, null),
           (29, 'victor.novak@mentorhub.local', 'laura.chen@mentorhub.local', interval '120 days', null, null),
           (29, 'thomas.grant@example.com',
            'irene.margaret.walsh@qa-faculty.northbridge-training-academy.example.com', interval '100 days', null,
            null),
           (30, 'daniel.kim@mentorhub.local',
            'irene.margaret.walsh@qa-faculty.northbridge-training-academy.example.com', interval '140 days',
            'irene.margaret.walsh@qa-faculty.northbridge-training-academy.example.com', interval '15 days'),
           (35, 'daniel.kim@mentorhub.local',
            'irene.margaret.walsh@qa-faculty.northbridge-training-academy.example.com', interval '140 days', null,
            null),
           (36, 'mentor@mentorhub.local', 'sarah.lopez@mentorhub.local', interval '147 days', null, null),
           -- Students who have not signed in yet, marked on the Mentor persona's students.
           (39, 'mentor@mentorhub.local', 'coordinator@mentorhub.local', interval '4 days', null, null),
           (42, 'mentor@mentorhub.local', 'coordinator@mentorhub.local', interval '1 day', null, null),
           (37, 'mentor@mentorhub.local', 'coordinator@mentorhub.local', interval '135 days', null, null),
           (31, 'mentor@mentorhub.local',
            'irene.margaret.walsh@qa-faculty.northbridge-training-academy.example.com', interval '135 days', null,
            null),
           (32, 'mentor@mentorhub.local', 'laura.chen@mentorhub.local', interval '130 days',
            'laura.chen@mentorhub.local', interval '50 days')),
     resolved as (
         select row_number() over (order by a.enrollment, a.mentor) as n,
                e.id                                                 as enrollment_id,
                e.track_id,
                e.student_id,
                mentor.id                                            as mentor_id,
                assigned_by.id                                       as assigned_by,
                now() - a.assigned_ago                               as assigned_at,
                removed_by.id                                        as removed_by,
                now() - a.removed_ago                                as removed_at
         from assignment a
                  join enrollments e on e.id = ('00000000-0000-4000-9000-' || lpad(a.enrollment::text, 12, '0'))::uuid
                  join users mentor on mentor.email = a.mentor
                  join users assigned_by on assigned_by.email = a.assigned_by
                  left join users removed_by on removed_by.email = a.removed_by),
     mentors as (
         insert into enrollment_mentors (enrollment_id, mentor_id, assigned_at, assigned_by)
             select enrollment_id, mentor_id, assigned_at, assigned_by
             from resolved
             where removed_at is null),
     change (n, removed, occurred_at, actor, track_id, student_id, mentor_id) as (
         select n, false, assigned_at, assigned_by, track_id, student_id, mentor_id
         from resolved
         union all
         select n, true, removed_at, removed_by, track_id, student_id, mentor_id
         from resolved
         where removed_at is not null)
-- Each change in the histories of the track, the student and the mentor, with the track as it was at that moment.
insert
into audit_log (id, occurred_at, actor_user_id, action, subject_type, subject_id, details)
select ('00000000-0000-4000-9' || (subject.k + case when c.removed then 6 else 3 end)::text || '00-'
            || lpad(c.n::text, 12, '0'))::uuid,
       c.occurred_at,
       c.actor,
       case subject.k
           when 0 then 'TRACK_ENROLLMENT_MENTOR_'
           when 1 then 'USER_MENTOR_'
           else 'USER_STUDENT_' end || case when c.removed then 'REMOVED' else 'ASSIGNED' end,
       case subject.k when 0 then 'TRACK' else 'USER' end,
       case subject.k when 0 then c.track_id when 1 then c.student_id else c.mentor_id end,
       case subject.k
           when 0 then jsonb_build_object('userId', c.student_id, 'mentorId', c.mentor_id)
           when 1 then jsonb_build_object('mentorId', c.mentor_id, 'track', track.reference)
           else jsonb_build_object('studentId', c.student_id, 'track', track.reference) end
from change c
         cross join (values (0), (1), (2)) as subject (k)
         join audit_log created
              on created.subject_type = 'TRACK' and created.subject_id = c.track_id
                  and created.action = 'TRACK_CREATED'
         cross join lateral (
    select jsonb_build_object(
                   'id', c.track_id,
                   'code', coalesce((select ch ->> 'newValue'
                                     from audit_log u
                                              cross join jsonb_array_elements(u.details -> 'changes') ch
                                     where u.subject_type = 'TRACK' and u.subject_id = c.track_id
                                       and u.action = 'TRACK_UPDATED' and ch ->> 'field' = 'code'
                                       and u.occurred_at < c.occurred_at
                                     order by u.occurred_at desc
                                     limit 1), created.details ->> 'code'),
                   'name', coalesce((select ch ->> 'newValue'
                                     from audit_log u
                                              cross join jsonb_array_elements(u.details -> 'changes') ch
                                     where u.subject_type = 'TRACK' and u.subject_id = c.track_id
                                       and u.action = 'TRACK_UPDATED' and ch ->> 'field' = 'name'
                                       and u.occurred_at < c.occurred_at
                                     order by u.occurred_at desc
                                     limit 1), created.details ->> 'name')) as reference) track;

-- The changes of the enrollments' cohorts (COH-3), in the order they were made, and the cohort each enrollment is in
-- now. Intake A was created with its students but Marcus Lane and Nadia Rahman, each added a moment after the creation
-- as the application writes them; Lucas Price later moved to Intake B, and Sienna Holt was taken out of it.
with change (n, enrollment, from_cohort, to_cohort, actor, occurred_at) as (
    select e,
           e,
           null::int,
           1,
           'coordinator@mentorhub.local',
           (select created_at from cohorts where id = '00000000-0000-4000-9900-000000000001')
               + e * interval '1 millisecond'
    from generate_series(1, 17) e
    union all
    values (18, 5, 1, 3, 'coordinator@mentorhub.local', now() - interval '30 days'),
           (19, 27, 3, null, 'coordinator@mentorhub.local', now() - interval '20 days')),
     resolved as (
         select c.n,
                e.id          as enrollment_id,
                e.track_id,
                e.student_id,
                actor.id      as actor,
                c.occurred_at,
                to_cohort.id  as to_id,
                case when from_cohort.id is not null
                         then jsonb_build_object('id', from_cohort.id, 'name', from_cohort.name)
                     else 'null'::jsonb end as from_ref,
                case when to_cohort.id is not null
                         then jsonb_build_object('id', to_cohort.id, 'name', to_cohort.name)
                     else 'null'::jsonb end as to_ref
         from change c
                  join enrollments e on e.id = ('00000000-0000-4000-9000-' || lpad(c.enrollment::text, 12, '0'))::uuid
                  join users actor on actor.email = c.actor
                  left join cohorts from_cohort
                            on from_cohort.id = ('00000000-0000-4000-9900-' || lpad(c.from_cohort::text, 12, '0'))::uuid
                  left join cohorts to_cohort
                            on to_cohort.id = ('00000000-0000-4000-9900-' || lpad(c.to_cohort::text, 12, '0'))::uuid),
     moved as (
         update enrollments e
             set cohort_id = last.to_id
             from (select distinct on (enrollment_id) enrollment_id, to_id
                   from resolved
                   order by enrollment_id, n desc) last
             where e.id = last.enrollment_id)
-- Each change in the histories of the track and the student, with the track as it was at that moment.
insert
into audit_log (id, occurred_at, actor_user_id, action, subject_type, subject_id, details)
select ('00000000-0000-4000-9' || case when subject.k = 0 then 'c' else 'd' end || '00-'
            || lpad(c.n::text, 12, '0'))::uuid,
       c.occurred_at,
       c.actor,
       case subject.k when 0 then 'TRACK_ENROLLMENT_COHORT_CHANGED' else 'USER_COHORT_CHANGED' end,
       case subject.k when 0 then 'TRACK' else 'USER' end,
       case subject.k when 0 then c.track_id else c.student_id end,
       case subject.k
           when 0 then jsonb_build_object('userId', c.student_id, 'from', c.from_ref, 'to', c.to_ref)
           else jsonb_build_object('track', track.reference, 'from', c.from_ref, 'to', c.to_ref) end
from resolved c
         cross join (values (0), (1)) as subject (k)
         join audit_log created
              on created.subject_type = 'TRACK' and created.subject_id = c.track_id
                  and created.action = 'TRACK_CREATED'
         cross join lateral (
    select jsonb_build_object(
                   'id', c.track_id,
                   'code', coalesce((select ch ->> 'newValue'
                                     from audit_log u
                                              cross join jsonb_array_elements(u.details -> 'changes') ch
                                     where u.subject_type = 'TRACK' and u.subject_id = c.track_id
                                       and u.action = 'TRACK_UPDATED' and ch ->> 'field' = 'code'
                                       and u.occurred_at < c.occurred_at
                                     order by u.occurred_at desc
                                     limit 1), created.details ->> 'code'),
                   'name', coalesce((select ch ->> 'newValue'
                                     from audit_log u
                                              cross join jsonb_array_elements(u.details -> 'changes') ch
                                     where u.subject_type = 'TRACK' and u.subject_id = c.track_id
                                       and u.action = 'TRACK_UPDATED' and ch ->> 'field' = 'name'
                                       and u.occurred_at < c.occurred_at
                                     order by u.occurred_at desc
                                     limit 1), created.details ->> 'name')) as reference) track;

-- The mentors of the cohorts (COH-9), assigned and removed as the mentors of the tracks are. Every mentor was assigned
-- while active with the mentor role and a mentor of the track, after the cohort was created, by a coordinator of the
-- track, and removed by one. Intake A of Software Engineering has six, more than its row holds, among them Thomas
-- Grant, who lost the mentor role afterwards, and Paul Becker, disabled afterwards, both marked; Mark Mentor leads its
-- students both directly and through the cohort. Intake B has two: Sarah Lopez, who also leads five of its students
-- directly, and Alma Admin-Mentor, who leads most of her students only through Intake A and Intake B, Ethan Reed among
-- them, and Penelope Ross and Rafael Santos both ways; Daniel Kim was assigned to it and removed a week later. Intake
-- C and the cohort of Frontend Development have none. The Evening Intake had two, Mark Mentor and Milo
-- Mentor-Coordinator, and lost them when it finished with the end of its last enrollment (COH-9), removed right after
-- the end was recorded by the one who ended it; Milo Mentor-Coordinator was removed from Software Engineering after
-- that (tracks.sql). Intake A, with Lily Barnes and Julia Webb ended and the others active, is the cohort to end.
-- Daniel Kim and Victor Novak are mentors of no cohort, so the students they lead stay two and none.
with assignment (n, cohort, mentor, assigned_by, assigned_ago, removed_by, removed_ago) as (
    values (1, 1, 'admin.mentor@mentorhub.local', 'sarah.lopez@mentorhub.local', interval '97 days', null,
            null::interval),
           (2, 1, 'konstantin.vasilenko@mentoring-staff.northbridge-training-academy.example.com',
            'coordinator@mentorhub.local', interval '27 days' - interval '1 minute', null, null),
           (3, 1, 'mentor@mentorhub.local', 'coordinator@mentorhub.local', interval '134 days', null, null),
           (4, 1, 'sarah.lopez@mentorhub.local', 'coordinator@mentorhub.local', interval '27 days', null, null),
           (5, 1, 'thomas.grant@example.com', 'coordinator@mentorhub.local', interval '98 days', null, null),
           (6, 3, 'admin.mentor@mentorhub.local', 'coordinator@mentorhub.local', interval '26 days', null, null),
           (7, 3, 'sarah.lopez@mentorhub.local', 'coordinator@mentorhub.local', interval '29 days' - interval '1 minute',
            null, null),
           (8, 1, 'paul.becker@mentorhub.local', 'coordinator@mentorhub.local', interval '133 days', null, null),
           (9, 3, 'daniel.kim@mentorhub.local', 'sarah.lopez@mentorhub.local', interval '28 days',
            'coordinator@mentorhub.local', interval '21 days'),
           (10, 6, 'mentor@mentorhub.local', 'sarah.lopez@mentorhub.local', interval '134 days', null, null),
           (11, 6, 'mentor.coordinator@mentorhub.local', 'sarah.lopez@mentorhub.local', interval '137 days', null,
            null)),
     resolved as (
         select a.n,
                c.id                    as cohort_id,
                c.name                  as cohort_name,
                c.track_id,
                mentor.id               as mentor_id,
                assigned_by.id          as assigned_by,
                now() - a.assigned_ago  as assigned_at,
                coalesce(removed_by.id, finished.ended_by) as removed_by,
                coalesce(now() - a.removed_ago,
                         finished.ended_at + row_number() over (partition by c.id, a.removed_ago is null
                             order by mentor.id) * interval '1 microsecond') as removed_at
         from assignment a
                  join cohorts c on c.id = ('00000000-0000-4000-9900-' || lpad(a.cohort::text, 12, '0'))::uuid
                  join users mentor on mentor.email = a.mentor
                  join users assigned_by on assigned_by.email = a.assigned_by
                  left join users removed_by on removed_by.email = a.removed_by
                  -- The last end of a cohort that has finished: ended enrollments and no active one.
                  left join lateral (
             select e.ended_by, e.ended_at
             from enrollments e
             where e.cohort_id = c.id and e.status = 'ENDED' and a.removed_ago is null
               and not exists (select 1 from enrollments o where o.cohort_id = c.id and o.status = 'ACTIVE')
             order by e.ended_at desc
             limit 1) finished on true),
     mentors as (
         insert into cohort_mentors (cohort_id, mentor_id, assigned_at, assigned_by)
             select cohort_id, mentor_id, assigned_at, assigned_by
             from resolved
             where removed_at is null),
     event as (
         select n, cohort_id, cohort_name, track_id, mentor_id, false as removed, assigned_at as occurred_at,
                assigned_by as actor
         from resolved
         union all
         select n, cohort_id, cohort_name, track_id, mentor_id, true, removed_at, removed_by
         from resolved
         where removed_at is not null)
-- Each assignment and removal in the histories of the track and the mentor, with the track as it was at that moment.
insert
into audit_log (id, occurred_at, actor_user_id, action, subject_type, subject_id, details)
select ('00000000-0000-4000-9' || case when subject.k = 0 then 'e' else 'f' end || '0'
            || case when c.removed then '1' else '0' end || '-' || lpad(c.n::text, 12, '0'))::uuid,
       c.occurred_at,
       c.actor,
       case subject.k when 0 then 'TRACK' else 'USER' end || '_COHORT_MENTOR_'
           || case when c.removed then 'REMOVED' else 'ASSIGNED' end,
       case subject.k when 0 then 'TRACK' else 'USER' end,
       case subject.k when 0 then c.track_id else c.mentor_id end,
       case subject.k
           when 0 then jsonb_build_object('cohort', jsonb_build_object('id', c.cohort_id, 'name', c.cohort_name),
                                          'mentorId', c.mentor_id)
           else jsonb_build_object('cohort', jsonb_build_object('id', c.cohort_id, 'name', c.cohort_name),
                                   'track', track.reference) end
from event c
         cross join (values (0), (1)) as subject (k)
         join audit_log created
              on created.subject_type = 'TRACK' and created.subject_id = c.track_id
                  and created.action = 'TRACK_CREATED'
         cross join lateral (
    select jsonb_build_object(
                   'id', c.track_id,
                   'code', coalesce((select ch ->> 'newValue'
                                     from audit_log u
                                              cross join jsonb_array_elements(u.details -> 'changes') ch
                                     where u.subject_type = 'TRACK' and u.subject_id = c.track_id
                                       and u.action = 'TRACK_UPDATED' and ch ->> 'field' = 'code'
                                       and u.occurred_at < c.occurred_at
                                     order by u.occurred_at desc
                                     limit 1), created.details ->> 'code'),
                   'name', coalesce((select ch ->> 'newValue'
                                     from audit_log u
                                              cross join jsonb_array_elements(u.details -> 'changes') ch
                                     where u.subject_type = 'TRACK' and u.subject_id = c.track_id
                                       and u.action = 'TRACK_UPDATED' and ch ->> 'field' = 'name'
                                       and u.occurred_at < c.occurred_at
                                     order by u.occurred_at desc
                                     limit 1), created.details ->> 'name')) as reference) track;

-- The ends of the enrollments (ENR-16) and the returns (ENR-17). The ended enrollments are ended above; Noah
-- Bennett's enrollment was ended when he left and returned when he came back, by a coordinator of the track: the end
-- removed his own mentors, Mark Mentor and Paul Becker, and he came back without them, led through Intake A. Each end
-- names the mentors the enrollment and its cohort had then (ENR-6.4), sorted by id: its own, still rows here and
-- removed below, and those of its cohort, from the cohort's history, the Evening Intake's included, whose removals
-- follow its last end. An enrollment stayed in the cohort it ended in.
with returned (enrollment, outcome, end_ago, ended_by, ended_ago, returned_by, returned_ago) as (
    values (3, 'WITHDRAWN', interval '121 days', 'coordinator@mentorhub.local', interval '121 days',
            'coordinator@mentorhub.local', interval '89 days')),
     event as (
         select right(e.id::text, 12) as n, false as returned, e.ended_at as occurred_at, e.ended_by as actor,
                e.id as enrollment_id, e.cohort_id, e.track_id, e.student_id, e.end_date, e.outcome
         from enrollments e
         where e.status = 'ENDED'
         union all
         select right(e.id::text, 12),
                k.returned,
                now() - case when k.returned then r.returned_ago else r.ended_ago end,
                case when k.returned then returned_by.id else ended_by.id end,
                e.id,
                e.cohort_id,
                e.track_id,
                e.student_id,
                (now() - r.end_ago)::date,
                r.outcome
         from returned r
                  join enrollments e on e.id = ('00000000-0000-4000-9000-' || lpad(r.enrollment::text, 12, '0'))::uuid
                  join users ended_by on ended_by.email = r.ended_by
                  join users returned_by on returned_by.email = r.returned_by
                  cross join (values (false), (true)) as k (returned))
-- Each end and return in the histories of the track and the student, with the track as it was at that moment.
insert
into audit_log (id, occurred_at, actor_user_id, action, subject_type, subject_id, details)
select ('00000000-0000-4000-9' || (subject.k + 1)::text || '0' || case when c.returned then '2' else '1' end || '-'
            || c.n)::uuid,
       c.occurred_at,
       c.actor,
       case subject.k when 0 then 'TRACK_' else 'USER_' end
           || case when c.returned then 'ENROLLMENT_RETURNED' else 'ENROLLMENT_ENDED' end,
       case subject.k when 0 then 'TRACK' else 'USER' end,
       case subject.k when 0 then c.track_id else c.student_id end,
       case
           when subject.k = 0 and c.returned then jsonb_build_object('userId', c.student_id)
           when subject.k = 0 then jsonb_build_object('userId', c.student_id,
                                                      'endDate', to_char(c.end_date, 'YYYY-MM-DD'),
                                                      'outcome', c.outcome, 'mentorIds', led.mentor_ids)
           when c.returned then jsonb_build_object('track', track.reference)
           else jsonb_build_object('track', track.reference, 'endDate', to_char(c.end_date, 'YYYY-MM-DD'),
                                   'outcome', c.outcome, 'mentorIds', led.mentor_ids) end
from event c
         cross join (values (0), (1)) as subject (k)
         cross join lateral (
    select coalesce(jsonb_agg(m.mentor_id order by m.mentor_id), '[]'::jsonb) as mentor_ids
    from (select own.mentor_id
          from enrollment_mentors own
          where own.enrollment_id = c.enrollment_id and own.assigned_at < c.occurred_at
          union
          select (a.details ->> 'mentorId')::uuid
          from audit_log a
          where a.subject_type = 'TRACK' and a.subject_id = c.track_id and a.action = 'TRACK_COHORT_MENTOR_ASSIGNED'
            and (a.details -> 'cohort' ->> 'id')::uuid = c.cohort_id and a.occurred_at < c.occurred_at
            and not exists (select 1
                            from audit_log r
                            where r.subject_type = 'TRACK' and r.subject_id = c.track_id
                              and r.action = 'TRACK_COHORT_MENTOR_REMOVED'
                              and r.details -> 'cohort' ->> 'id' = a.details -> 'cohort' ->> 'id'
                              and r.details ->> 'mentorId' = a.details ->> 'mentorId'
                              and r.occurred_at > a.occurred_at and r.occurred_at < c.occurred_at)) m) led
         join audit_log created
              on created.subject_type = 'TRACK' and created.subject_id = c.track_id
                  and created.action = 'TRACK_CREATED'
         cross join lateral (
    select jsonb_build_object(
                   'id', c.track_id,
                   'code', coalesce((select ch ->> 'newValue'
                                     from audit_log u
                                              cross join jsonb_array_elements(u.details -> 'changes') ch
                                     where u.subject_type = 'TRACK' and u.subject_id = c.track_id
                                       and u.action = 'TRACK_UPDATED' and ch ->> 'field' = 'code'
                                       and u.occurred_at < c.occurred_at
                                     order by u.occurred_at desc
                                     limit 1), created.details ->> 'code'),
                   'name', coalesce((select ch ->> 'newValue'
                                     from audit_log u
                                              cross join jsonb_array_elements(u.details -> 'changes') ch
                                     where u.subject_type = 'TRACK' and u.subject_id = c.track_id
                                       and u.action = 'TRACK_UPDATED' and ch ->> 'field' = 'name'
                                       and u.occurred_at < c.occurred_at
                                     order by u.occurred_at desc
                                     limit 1), created.details ->> 'name')) as reference) track;

-- Each end in the history of each mentor it names (ENR-6.4), at the moment of the end, with the track as the
-- student's entry gives it and the cohort the enrollment ended in.
insert into audit_log (id, occurred_at, actor_user_id, action, subject_type, subject_id, details)
select ('00000000-0000-4000-9103-' || lpad((right(ended.id::text, 12)::bigint * 100 + m.place)::text, 12, '0'))::uuid,
       ended.occurred_at,
       ended.actor_user_id,
       'USER_STUDENT_ENROLLMENT_ENDED',
       'USER',
       m.mentor_id::uuid,
       jsonb_build_object('studentId', ended.details -> 'userId', 'track', student.details -> 'track',
                          'endDate', ended.details -> 'endDate', 'outcome', ended.details -> 'outcome')
           || case when c.id is null then '{}'::jsonb
                   else jsonb_build_object('cohort', jsonb_build_object('id', c.id, 'name', c.name)) end
from audit_log ended
         join audit_log student on student.id = ('00000000-0000-4000-9201-' || right(ended.id::text, 12))::uuid
         join enrollments e on e.id = ('00000000-0000-4000-9000-' || right(ended.id::text, 12))::uuid
         left join cohorts c on c.id = e.cohort_id
         cross join jsonb_array_elements_text(ended.details -> 'mentorIds') with ordinality as m (mentor_id, place)
where ended.action = 'TRACK_ENROLLMENT_ENDED';

-- The end removed the enrollment's own mentors (ENR-16): those assigned before an end, so Noah Bennett's too.
delete
from enrollment_mentors m
    using audit_log ended
where ended.id = ('00000000-0000-4000-9101-' || right(m.enrollment_id::text, 12))::uuid
  and ended.occurred_at > m.assigned_at;

-- The student's access that followed each end, return and enrollment (ENR-18), in the student's history right after
-- the entry of the change, by its actor: the change of roles, then the disabling or enabling. Lily Barnes, Julia
-- Webb, Henry Ellis, Rosa Delgado and Owen Fisher were left without an active enrollment and disabled with the reason
-- of the outcome
-- (an administrator enabled Lily Barnes later, users.sql); Noah Bennett too, until his return gave his access back;
-- the Student persona until she was enrolled on Quality Assurance.
insert into audit_log (id, occurred_at, actor_user_id, action, subject_type, subject_id, details)
select ('00000000-0000-4000-920' || s.kind || '-' || lpad(s.n::text, 12, '0'))::uuid,
       change.occurred_at + s.step * interval '1 millisecond',
       change.actor_user_id,
       s.action,
       'USER',
       change.subject_id,
       s.details::jsonb
from (values (6, '1', 3, 1, 'USER_ROLES_CHANGED', '{"rolesAdded": [], "rolesRemoved": ["STUDENT"]}'),
             (6, '1', 4, 2, 'USER_DISABLED', '{"reason": "EXPELLED"}'),
             (15, '1', 3, 1, 'USER_ROLES_CHANGED', '{"rolesAdded": [], "rolesRemoved": ["STUDENT"]}'),
             (15, '1', 4, 2, 'USER_DISABLED', '{"reason": "GRADUATED"}'),
             (35, '1', 3, 1, 'USER_ROLES_CHANGED', '{"rolesAdded": [], "rolesRemoved": ["STUDENT"]}'),
             (35, '1', 4, 2, 'USER_DISABLED', '{"reason": "GRADUATED"}'),
             (37, '1', 3, 1, 'USER_ROLES_CHANGED', '{"rolesAdded": [], "rolesRemoved": ["STUDENT"]}'),
             (37, '1', 4, 2, 'USER_DISABLED', '{"reason": "LEFT_PROGRAM"}'),
             (38, '1', 3, 1, 'USER_ROLES_CHANGED', '{"rolesAdded": [], "rolesRemoved": ["STUDENT"]}'),
             (38, '1', 4, 2, 'USER_DISABLED', '{"reason": "EXPELLED"}'),
             (36, '1', 3, 1, 'USER_ROLES_CHANGED', '{"rolesAdded": [], "rolesRemoved": ["STUDENT"]}'),
             (36, '1', 4, 2, 'USER_DISABLED', '{"reason": "LEFT_PROGRAM"}'),
             (29, '0', 7, 1, 'USER_ROLES_CHANGED', '{"rolesAdded": ["STUDENT"], "rolesRemoved": []}'),
             (29, '0', 8, 2, 'USER_ENABLED', '{"reason": "LEFT_PROGRAM"}'),
             (3, '1', 3, 1, 'USER_ROLES_CHANGED', '{"rolesAdded": [], "rolesRemoved": ["STUDENT"]}'),
             (3, '1', 4, 2, 'USER_DISABLED', '{"reason": "LEFT_PROGRAM"}'),
             (3, '2', 5, 1, 'USER_ROLES_CHANGED', '{"rolesAdded": ["STUDENT"], "rolesRemoved": []}'),
             (3, '2', 6, 2, 'USER_ENABLED', '{"reason": "LEFT_PROGRAM"}'))
         as s (n, base, kind, step, action, details)
         join audit_log change
              on change.id = ('00000000-0000-4000-920' || s.base || '-' || lpad(s.n::text, 12, '0'))::uuid;

-- The first sign-in of each student enrolled before signing in (ENR-6, AUD-7): the acceptance that linked the first
-- identity of a user with an active enrollment, in the track's history at the moment of the acceptance, by the student.
insert into audit_log (id, occurred_at, actor_user_id, action, subject_type, subject_id, details)
select ('00000000-0000-4000-9104-' || right(e.id::text, 12))::uuid,
       accepted.occurred_at,
       accepted.subject_id,
       'TRACK_STUDENT_SIGNED_IN',
       'TRACK',
       e.track_id,
       jsonb_build_object('userId', e.student_id)
from audit_log accepted
         join enrollments e
              on e.student_id = accepted.subject_id and e.created_at < accepted.occurred_at
                  and (e.ended_at is null or e.ended_at > accepted.occurred_at)
where accepted.action = 'USER_INVITATION_ACCEPTED'
  and (accepted.details ->> 'identityLinked')::boolean;
