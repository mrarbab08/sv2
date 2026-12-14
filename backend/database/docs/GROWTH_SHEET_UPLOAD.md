# Growth Sheet Upload API

## Endpoint

- **POST** `/api/growth-sheet/upload` (multipart/form-data)
- **Auth:** Required (JWT)

## Form parameters

| Parameter            | Type    | Required | Description                    |
|----------------------|---------|----------|--------------------------------|
| file                 | File    | Yes      | CSV or Excel (.xlsx)           |
| districtId           | Integer | Yes      | District ID                    |
| academicYearId        | Integer | Yes      | Academic year ID               |
| districtQuarterId    | Integer | Yes      | Quarter ID (e.g. Q1, PA1, MOY)  |
| uploadedBy           | String  | No       | User identifier                |

**Campus** is not a form parameter; it is read from the sheet (see **Campus Id** below).

## Expected sheet columns (header row)

Columns are matched **case-insensitively** with common variants (e.g. "Local Id", "LocalID").

| Purpose   | Example header names   | Maps to / Notes                                          |
|-----------|------------------------|----------------------------------------------------------|
| Campus    | Campus Id, CampusID    | Numeric campus ID from sheet (first row); inserted as-is |
| Student   | Local Id, LocalID      | Students.LocalId                                         |
|           | First Name, FirstName             | Students.FirstName                       |
|           | Last Name, LastName               | Students.LastName                        |
|           | Grade, Grade Code                | Grades (by GradeCode)                     |
|           | Subject, Subject Code             | Subjects (by SubjectCode)                  |
| Teacher   | Teacher Id, TeacherID            | Teachers.TeacherIdExternal               |
|           | Teacher First Name, etc.          | Used when creating new teacher           |
| Assessment| STAAR                            | StudentGrowthRecords.STAAR               |
|           | STAAR Per Level                   | StudentGrowthRecords.STAARPerLevel        |
|           | Quarter Score                    | StudentGrowthRecords.QuarterScore        |
|           | Quarter Per Level                 | StudentGrowthRecords.QuarterPerLevel     |
| Optional  | Special Ed, Economic Disadvantage, Emergent Bilingual, Ethnicity, Test Lang | Students demographics |

**Not from sheet (stored as NULL on upload):** Delta, Growth, HB1416, HB1416Delta, TotalGrowthForQuarter, App, Meets, Masters, CS. These will be calculated later from STAARPerLevel and QuarterPerLevel (e.g. via Rawscores cut scores).

## Scale and performance

- **15k+ rows** are supported. The implementation:
  - Parses CSV/Excel in batches (2k rows per read batch).
  - Resolves Grade/Subject once into in-memory maps.
  - Loads/inserts Teachers and Students in batches (500 per chunk).
  - Inserts **StudentGrowthRecords** via JDBC batch updates (1k per batch).
- **Recommendation:** For very large files (e.g. 20k+), prefer **CSV** for faster parsing and lower memory; ensure Grades and Subjects are seeded so codes in the sheet exist in the DB.

## File limits

- Max file size: **50MB** (configurable via `spring.servlet.multipart.max-file-size`).
