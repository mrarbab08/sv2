# Prerequisites

1. Admin user can create USA states (**States** table).
2. Admin user can create Districts against a state (**Districts** → StateId).
3. Admin can create Campuses against a particular District. Campus is categorized (**CampusCategories**: Elementary School, High School, etc.), has a campus code (RE, ME, etc.), and admin can input Campus ID separately (CampusIdExternal). **Campuses** table links to District and CampusCategory.
4. Admin can create quarter definitions and associate them to districts. Quarter definitions use QuarterCode (BOY, PA1, PA2, MOY, PA3, PA4, PA5, EOY) and StartDate/EndDate. **DistrictQuarters** links districts to quarters; the same quarter definition can be associated to multiple districts. Different districts can have different numbers of quarters (e.g. 4 vs 6).
5. Academic year sets (e.g. 2024-2025, 2025-2026) are stored in **AcademicYears** with YearLabel, StartDate, and EndDate. All data is tied to an academic year; when the user selects a year from the dropdown (e.g. 2025-2026), that year's data is loaded on the frontend.
6. Tables: **Students**, **Teachers**, **Campuses**, **Grades**. Grades are shared; **CampusGrades** links which grades are offered at which campus (many-to-many: same grade can be at multiple campuses, same campus can have multiple grades).
7. User roles: SuperAdmin, DistrictAdmin, Principal (campus-level; was CampusAdmin), Teacher. A user can have **multiple roles**. **Users** holds identity only (Email, DisplayName, etc.). **UserRoleAssignments** links each user to one or more roles, with **scope per assignment**: SuperAdmin = all NULL (global); DistrictAdmin = DistrictId set, CampusId NULL; Principal = DistrictId + CampusId set; Teacher = TeacherId set (DistrictId/CampusId optional). Each role can be assigned for a particular district and/or campus.

---

## Scale and multi-district

The system handles **multiple districts**. Each district has its own campuses, quarters (typically **4–6 per year**, e.g. BOY, PA1, PA2, MOY, PA3, EOY), and academic years. **Growth sheet uploads** are per quarter per campus: each upload can contain **on the order of 10,000–20,000 student records** (StudentGrowthRecords). Students and teachers are scoped by **campus** (Campuses → DistrictId), so “students in a district” = students at that district’s campuses; growth data is always tied to an upload that has **DistrictId**, **CampusId**, **AcademicYearId**, and **DistrictQuarterId**. All growth and upload tables support filtering by district. Indexes are in place for high-volume queries (e.g. by GrowthSheetUploadId, by DistrictId + AcademicYearId + DistrictQuarterId, and by Campus/District where needed).

---

## Rule 1 — Growth sheet

Growth sheets are received every quarter from the district, uploaded via the web portal, parsed, and stored in the database. Each upload is recorded in **GrowthSheetUploads** (linked to District, AcademicYearId, DistrictQuarterId). Teachers are stored in **Teachers**; Students in **Students** (identified by LocalId per Campus). Student growth–specific data (STAAR, quarter score, Delta, Growth, HB 1416, App, Meets, Masters, CS, etc.) is stored in **StudentGrowthRecords**: one row per student per subject **per upload** (hence per quarter and academic year). Each row includes **CampusId**, **GradeId**, and **TeacherId** for that quarter — so when a student’s grade changes each year or campus changes (e.g. mid-year move), historical growth stays correct. **Students** keeps CampusId/GradeId as **current** enrollment for matching new uploads and UI. Grades are in **Grades**; **CampusGrades** associates grades to campuses. Same teacher can teach different grades and subjects at the same campus (**TeacherCampusAssignments**: Teacher + Campus + Grade + Subject + AcademicYear).

**Class / teacher–student association can change by quarter.** The DB supports this because the association is stored **per record** in **StudentGrowthRecords** (GrowthSheetUploadId + StudentId + SubjectId + TeacherId), not at the Student level. Example: Quarter 1 — Grade 5, RLA — Students A and B are in Teacher X’s class; Student C is in Teacher Y’s class. Quarter 2 — class changes; Students A and C are now in Teacher Z’s class. When you query **Quarter 1** records (filter by the Q1 GrowthSheetUploadId), you get the Q1 association (A,B→X; C→Y). When you query **Quarter 2** records (filter by the Q2 GrowthSheetUploadId), you get the Q2 association (A,C→Z). No schema change is needed; each quarter’s sheet upload produces its own set of **StudentGrowthRecords** with the correct TeacherId for that quarter.

## Rule 2 — Rawscores sheet

During file upload certain calculations will be performed against each row. Major columns used are STAAR and Growth; STAAR Per Level and Quarter Per Level will be calculated using the Rawscores sheet. The system compares STAAR and Growth percentage from the sheet and returns the scoring as defined in Rawscores. The Rawscores sheet is updated every year.

## Rule 3 — CCMR sheet

CCMR is received as a **single Excel file** with **multiple spreadsheets (tabs)** named by month. One upload = one file in **CCMRSheetUploads** (DistrictId, AcademicYearId, Status e.g. Staged/Completed). Each tab is recorded in **CCMRUploadTabs** (MonthNumber 1–12, TabName e.g. January). **The same set of students appears in every tab**; student identity is stored once per upload in **CCMRUploadStudents** (one row per student: CampusId, LocalId, First/Last Name, Grade, DateEntered, AcademyCode; unique per upload + Campus + LocalId; **StudentId** set when matched to Growth). Monthly metrics are in **CCMRUploadMonthlyMetrics**: one row per tab per student (Credits, CCMRMET, PlanA, PlanB), linked to **CCMRUploadTabId** and **CCMRUploadStudentId**. Campus must be resolved from the sheet to **CampusId** before insert.

## Rule 4 — CCMR and Growth students

Students are already loaded from the Growth sheet. On CCMR upload or in a separate step, compare **CCMRUploadStudents** (LocalId, CampusId) with **Students** (LocalId per Campus). When a match is found, set **CCMRUploadStudents.StudentId** to the matched **Students.StudentId**; unmatched rows keep StudentId NULL. This links CCMR data to the same student records used for growth.

## Rule 5 — All Campuses daily Attendance

A sheet is uploaded **against a district** and represents **attendance and absent counts on a daily basis for each campus**. The sheet is **uploaded weekly**. A single Excel file contains **multiple spreadsheets (tabs)** named by **campus code** (one tab per campus). Each upload is recorded in **CampusAttendanceUploads** (DistrictId, AcademicYearId, FileName, UploadedAt, Status). Daily rows are stored in **CampusDailyAttendance** (**DistrictId**, optional **AcademicYearId**, and **CampusCode** from the sheet, matching **Campuses** for that district): one row per campus code per date within that upload, with columns from the sheet (AttendanceDate, DayOfWeek, CampusADA, Enrollment, AbsentCount, EstimatedMissed, AbsGoal, StudentsAbsent). Populate **AcademicYearId** from the upload when present; the upload’s year is optional, so the row’s year is not tied with a composite foreign key to the upload.

## Rule 6 — Individual Attendance Sheet

An **individual attendance sheet** represents **attendance detail for each student** (one row per student). Each upload is recorded in **IndividualAttendanceUploads** (DistrictId, AcademicYearId, DistrictQuarterId e.g. Q2, FileName, UploadedAt, Status). Row data is stored in **IndividualAttendanceRecords**: one row per student per upload, with columns from the sheet (LocalId, StudentName, TotalEnrolledDays, AttendanceDays, AbsentDays, % ADA → ADA). **StudentId** can be set when matched to **Students** (e.g. by LocalId + Campus).

## Rule 7 — Teacher Assessment (T-TESS)

A **teacher assessment sheet** (e.g. T-TESS) provides **teacher evaluation scores** and indicates **which teacher is associated with which campus, grade, and subject**. Each upload is recorded in **TeacherAssessmentUploads** (DistrictId, AcademicYearId, FileName, UploadedAt, Status). Row data is stored in **TeacherAssessmentRecords**: one row per evaluation, with **DistrictId** and **AcademicYearId** copied from the parent **TeacherAssessmentUploads** row, plus columns from the sheet (Teacher First/Last Name, **TeacherIdExternal** as the sheet id string, Subjects, Grade, Evaluation Date, Appraiser name/title, Campus, Walkthrough 1–3 Score, Observation Score). **TeacherIdExternal** is not validated against **Teachers**. **CampusCode** stores the sheet campus code; **Subjects** and **Grade** hold subject and grade text from the sheet.

## Rule 8 — Student Standards (reference: 5G Quarter 1 (2025-2026) Standards.csv)

**Required return format:** one row per student, with **dynamic columns** for each standard (e.g. 5.1.A [P], 5.1.B [P], 5.1.D [P], 5.1.F [P], 5.2.A [S], … 5.5(A) [R]). Standard column **names and count are dynamic** and vary by grade, subject, and quarter (e.g. quarter 1 = 7 columns, quarter 2 = 12 columns; different grades/subjects can have different codes).

**DB structure:** **StudentStandardsUploads** (file metadata) → **StudentStandardsColumns** (standard column names stored once per upload/subject; defines the dynamic columns) → **StudentStandardsRecords** (one per student: LocalId, StudentName, SubjectFromSheet, Grade) → **StudentStandardsValues** (EAV: StandardCode, StandardValue per row). To return data in the sheet format, build a dynamic SQL from **StudentStandardsColumns** (e.g. MAX(CASE WHEN StandardCode = … THEN StandardValue END) for each column) and run it; result set will look like: