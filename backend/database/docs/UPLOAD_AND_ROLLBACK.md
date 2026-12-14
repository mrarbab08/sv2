# Sheet Upload and Rollback (Wrong Upload) Guide

## Each Upload = One Quarter’s Records

- Every growth sheet upload is **one quarter** (e.g. Quarter 1, Quarter 2) for a given campus/academic year.
- **GrowthSheetUploads** stores that: `DistrictQuarterId`, `AcademicYearId`, `CampusId`, etc.
- Quarter 1 upload → one row in GrowthSheetUploads, many rows in StudentGrowthRecords (and new Students/Teachers if first time).
- Quarter 2 upload → another row in GrowthSheetUploads, more StudentGrowthRecords; **new** Students or Teachers may be added if they appear only in Q2.

So: **you must not delete Students or Teachers that are shared with other quarters** (e.g. Q1). You only want to undo the **wrong quarter’s** upload and, if you choose, remove **only the new** Students/Teachers that were created by that wrong upload and exist nowhere else.

---

## Example: Q1 Good, Q2 Wrong

- **Quarter 1** uploaded and correct → Students A, B, C and Teachers X, Y have growth records in Q1.
- **Quarter 2** uploaded but **wrong sheet** → Same Students A, B, C and Teachers X, Y get growth records in Q2 (wrong). The Q2 sheet might also introduce **new** Students D, E and Teacher Z.

What we need:

1. **Remove only Q2’s growth data**  
   → Delete **StudentGrowthRecords** for the Q2 upload and the **GrowthSheetUploads** row for Q2.  
   → Q1 data (and Students A,B,C and Teachers X,Y) stay.

2. **Do not delete** Students A, B, C or Teachers X, Y  
   → They are used in Q1 (and possibly other quarters).

3. **Optionally remove “new” rows from the wrong upload**  
   → Students D, E and Teacher Z were created only when we parsed the wrong Q2 sheet and have **no** growth records in any other upload.  
   → We can delete **only** those (D, E, Z) if we track which upload created them.

---

## Flow: What Happens on Growth Sheet Upload

1. **Upload record** → One row in `GrowthSheetUploads` (per quarter: DistrictQuarterId, AcademicYearId, CampusId, FileName, UploadedAt, Status, …).
2. **Parse sheet** → Records go to:
   - **Teachers** – insert if `TeacherIdExternal` does not exist.
   - **Students** – insert if `CampusId` + `LocalId` does not exist.
   - **StudentGrowthRecords** – one per student per subject **for this upload** (links GrowthSheetUploadId, StudentId, TeacherId).

So: **GrowthSheetUploads** is the anchor for “this quarter’s upload.” All growth data for that quarter is in **StudentGrowthRecords** with that **GrowthSheetUploadId**. Students and Teachers are **shared** across quarters.

---

## If the Wrong Quarter’s Sheet Is Uploaded: What to Delete

### Step 1 – Always: Remove that quarter’s growth data (no schema change)

Delete only data that **belongs to that upload** (e.g. wrong Q2):

1. **StudentGrowthRecords** WHERE `GrowthSheetUploadId = @UploadId`
2. **GrowthSheetUploads** WHERE `GrowthSheetUploadId = @UploadId`

- **Do not** delete Students or Teachers here: they may be used in Quarter 1 or other quarters.
- Result: The wrong quarter’s growth data is gone; the upload row is gone. All Students and Teachers remain. Q1 (and other quarters) are unchanged.

Any **new** Students or Teachers that were created only when parsing the wrong Q2 sheet will remain in the tables but will have **no** growth records (they only existed in that wrong upload). You can leave them for manual cleanup or remove them with Step 2.

### Step 2 – Optional: Remove only “new” Students/Teachers from the wrong upload

To remove **only** Students and Teachers that were **created by this upload** and are **not used in any other quarter** (no other StudentGrowthRecords, no CCMR, etc.):

1. Add nullable **GrowthSheetUploadId** to `Students` and `Teachers` (see `database/migrations/add_upload_origin_optional.sql`).
2. When parsing, on **insert** of a new Student or Teacher, set this column to the current `GrowthSheetUploadId`.
3. On rollback, after deleting StudentGrowthRecords for that upload:
   - Delete **Students** where `GrowthSheetUploadId = @UploadId` and they have no other references (no other growth records, no CCMR, IndividualAttendance, StudentStandards, etc.).
   - Delete **Teachers** where `GrowthSheetUploadId = @UploadId` and they have no other references (no other growth records, no TeacherCampusAssignments, TeacherAssessmentRecords, UserRoleAssignments).
   - Set `GrowthSheetUploadId = NULL` on any remaining Students/Teachers that still point to this upload (so the FK allows deleting the upload row).
   - Delete **GrowthSheetUploads** WHERE `GrowthSheetUploadId = @UploadId`.

This way you never delete Students or Teachers that are used in Quarter 1 or any other quarter; you only delete the “new” ones that came only from the wrong sheet.

---

## Summary Table

| Goal | Action |
|------|--------|
| Remove wrong quarter’s growth data only | Delete StudentGrowthRecords for that GrowthSheetUploadId, then delete that GrowthSheetUploads row. **Do not** delete Students/Teachers. |
| Also remove new Students/Teachers that only came from wrong upload | Use **GrowthSheetUploadId**; delete only those with no other references; clear the column on the rest; then delete the upload row. |

---

## Recommended Table Structure (Already in Schema)

- **GrowthSheetUploads** – One row per upload (per quarter):  
  `GrowthSheetUploadId`, `DistrictId`, `CampusId`, `AcademicYearId`, `DistrictQuarterId`, `FileName`, `UploadedAt`, `Status`, …
- **StudentGrowthRecords** – Per upload: `GrowthSheetUploadId`, `StudentId`, `TeacherId`, …  
  So each quarter’s records are isolated by GrowthSheetUploadId.

Optional (for removing “new only” students/teachers):

- **Students** – Add `GrowthSheetUploadId INT NULL` (FK to GrowthSheetUploads).
- **Teachers** – Add `GrowthSheetUploadId INT NULL` (FK to GrowthSheetUploads).

---

## Delete Order (FK Dependencies)

When rolling back upload `@UploadId`:

| Order | Table                     | Condition |
|-------|---------------------------|-----------|
| 1     | StudentGrowthRecords      | GrowthSheetUploadId = @Id |
| 2     | (Optional) Students       | GrowthSheetUploadId = @Id and no other references |
| 3     | (Optional) Teachers       | GrowthSheetUploadId = @Id and no other references |
| 4     | (Optional) SET NULL       | Students/Teachers still pointing to @Id → set GrowthSheetUploadId = NULL |
| 5     | GrowthSheetUploads        | GrowthSheetUploadId = @Id |

For “quarter rollback only” (Step 1), use order 1 and 5 only.

---

## Finding the Wrong Upload (e.g. Quarter 2)

- By **upload id:** from UI: “Delete this upload” → pass `GrowthSheetUploadId`.
- By **quarter:**  
  `SELECT * FROM dbo.GrowthSheetUploads WHERE DistrictQuarterId = @Q2Id AND AcademicYearId = @YearId ORDER BY UploadedAt DESC`
- By **recent:**  
  `SELECT * FROM dbo.GrowthSheetUploads ORDER BY UploadedAt DESC`

Then run: `EXEC dbo.usp_RollbackGrowthSheetUpload @GrowthSheetUploadId;` (see `database/scripts/rollback_growth_upload.sql`).
