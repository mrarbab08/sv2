# Growth Metrics Guide for Stakeholders

**Audience:** District leaders, principals, instructional coaches, and other non-technical stakeholders  
**Purpose:** Explain what the system calculates today after a growth sheet is uploaded, in plain language, with formulas  
**Last updated:** August 2026

---

## 1. What this document covers

When a district uploads a **growth sheet** (CSV or Excel), the system:

1. Stores student assessment data from the file (STAAR score, quarter score, student/teacher/campus info).
2. **Automatically calculates** performance metrics for each student record.
3. **Rolls those up** into campus, teacher, category, and district reports.

This guide explains **how those calculated numbers are produced** — not how to use the upload screen.

---

## 2. Data from the sheet vs. calculated by the system

| Field | Source | Meaning |
|-------|--------|---------|
| STAAR | Growth sheet | Prior STAAR performance (percentage) |
| Quarter Score | Growth sheet | Current quarter benchmark score (percentage) |
| Student, campus, grade, subject, teacher | Growth sheet | Who took the assessment and in what context |
| **App, Meets, Masters** | **Calculated** | Did the quarter score reach Approach / Meet / Master cut points? |
| **Component Score (CS)** | **Calculated** | Combined “approach + meet + master” score (0–100%) |
| **STAAR Performance Level** | **Calculated** | Band 0–5 from STAAR vs cut scores |
| **Quarter Performance Level** | **Calculated** | Band 0–5 from quarter score vs cut scores |
| **Delta** | **Calculated** | How many bands the student moved |
| **Growth** | **Calculated** | Points earned for maintaining or improving performance |
| **HB1416 / HB1416 Delta** | **Calculated** | Extra credit for low STAAR performers who improve |
| **Total Growth for Quarter** | **Calculated** | Growth + HB1416 Delta |

**Important:** Component Score and Growth are **not typed into the sheet**. They are computed using quarter scores, STAAR scores, and district **Rawscores** cut-point tables.

---

## 3. Reference data: performance bands and cut scores

### 3.1 Performance bands (levels 0–5)

Both STAAR and quarter scores are mapped to the same six bands:

| Level | Plain-language label |
|------:|----------------------|
| 0 | Did Not Meet (High) |
| 1 | Approach |
| 2 | High Approach |
| 3 | Meet |
| 4 | Master |
| 5 | Above Masters |

### 3.2 Where cut scores come from

The system uses **Rawscores** records (uploaded separately per district) that define score thresholds for each subject, grade, and test language.

- **STAAR performance level** uses standard GL cut columns (`ApproachGL`, `MeetGL`, etc.).
- **Quarter performance level** and **App / Meets / Masters flags** use the **Latest** cut columns (`ApproachGLLatest`, `MeetGLLatest`, `MasterGLLatest`, etc.).

For STAAR banding, the system compares against the **previous grade’s** cut scores for that subject (standard accountability practice).

### 3.3 Subjects with special handling

| Subject codes | Behavior |
|---------------|----------|
| **BIO, SCIENCE, SOCIAL, USHIST** | STAAR performance level is **not** calculated → **Growth is usually blank** for these subjects |
| All other subjects | Full STAAR + quarter + growth calculation |

Growth **reports** also **exclude** BIO, SCIENCE, SOCIAL, and USHIST when averaging growth across the district/campus/teacher.

---

## 4. Component Score (CS)

Component Score answers: *“How well is this student performing against Approach, Meet, and Master expectations this quarter?”*

### 4.1 Step 1 — Three yes/no flags

For each student record, the system compares **Quarter Score** to three cut points:

| Flag | Question asked | Rule |
|------|----------------|------|
| **App** | Did the student reach **Approach**? | `1` if Quarter Score ≥ Approach cut, else `0` |
| **Meets** | Did the student reach **Meet**? | `1` if Quarter Score ≥ Meet cut, else `0` |
| **Masters** | Did the student reach **Master**? | `1` if Quarter Score ≥ Master cut, else `0` |

Each flag is stored as **0 or 1**. If quarter score or a cut score is missing, that flag (and CS) may be blank.

### 4.2 Step 2 — Component Score formula

**Formula:**

```
Component Score (CS) = ((App + Meets + Masters) ÷ 3) × 100
```

**Examples:**

| App | Meets | Masters | Calculation | CS |
|----:|------:|--------:|-------------|---:|
| 0 | 0 | 0 | (0 + 0 + 0) ÷ 3 × 100 | **0%** |
| 1 | 0 | 0 | (1 + 0 + 0) ÷ 3 × 100 | **33.33%** |
| 1 | 1 | 0 | (1 + 1 + 0) ÷ 3 × 100 | **66.67%** |
| 1 | 1 | 1 | (1 + 1 + 1) ÷ 3 × 100 | **100%** |

CS is stored as a percentage (e.g., `66.6667`).

### 4.3 How reports show Component Score

Reports **average** student CS values from the **latest growth upload** for the selected district, year, and quarter.

**Inclusion rules for CS averages:**

- STAAR is present  
- Quarter Score is present  
- Quarter Score is not zero  

Optional filters (grade, subject, special education, economic disadvantage, etc.) can narrow the average.

**Report formula:**

```
Report Component Score = Average(CS) across qualifying student records
```

Rounded to **2 decimal places** in dashboards.

**Related report fields:**

```
Report % Approaching  = Average(App × 100)
Report % Meets        = Average(Meets × 100)
Report % Masters      = Average(Masters × 100)
```

These three percentages appear on the district “overall metrics” view and describe what share of students hit each threshold.

---

## 5. Growth

Growth answers: *“Did this student maintain or improve their performance level from STAAR to the current quarter?”*

Growth uses **performance bands (0–5)**, not raw percentage differences.

### 5.1 Step 1 — Performance levels

```
STAAR Performance Level  = band (0–5) from STAAR score vs Rawscores GL cuts
Quarter Performance Level = band (0–5) from Quarter Score vs Rawscores Latest cuts
```

### 5.2 Step 2 — Delta (movement)

**Formula:**

```
Delta = Quarter Performance Level − STAAR Performance Level
```

| Delta | Meaning |
|------:|---------|
| 0 | Same band — held steady |
| +1 or more | Moved up one or more bands — improved |
| Negative | Moved down — declined |

### 5.3 Step 3 — Base Growth points

Base **Growth** is stored as a decimal (0, 0.5, 1.0, or 1.25). Rules are applied in order:

| # | Condition | Growth points |
|---|-----------|---------------|
| 1 | STAAR level is **4 or 5** (Master / Above Masters) **and** Delta = 0 | **1.0** |
| 2 | STAAR level is **1, 2, or 3** **and** Delta = 0 | **0.5** |
| 3 | STAAR level is **0** **and** Delta = 0 | **0.0** |
| 4 | STAAR level is **0–4** **and** Delta > 0 (improved) | **1.0** |

**Bonus (added on top of the rules above):**

| Condition | Extra points |
|-----------|--------------|
| STAAR level is **0 or 1** **and** Quarter level is **2–5** | **+0.25** |

**Plain-language summary:**

- **High performers (Master+) who stay high** → full growth credit (1.0).
- **Mid performers who stay steady** → half credit (0.5).
- **Lowest performers who stay at bottom** → no credit (0.0).
- **Anyone who moves up** (except already at level 5 with no room to grow) → full credit (1.0).
- **Low STAAR students who reach High Approach or better** → extra quarter-point (+0.25).

If STAAR level or Delta cannot be calculated, Growth is blank.

### 5.4 Step 4 — HB1416 adjustment

Texas **HB 1416** provides additional recognition for students who started very low on STAAR.

**HB1416 flag:**

```
HB1416 = 1  if STAAR Performance Level is 0 or 1
HB1416 = 0  otherwise
```

**HB1416 Delta (extra quarter credit):**

```
HB1416 Delta = 0.25   if HB1416 = 1 AND Quarter Performance Level > 1
HB1416 Delta = 0     otherwise
```

### 5.5 Step 5 — Total Growth for Quarter

**Formula:**

```
Total Growth for Quarter = Growth + HB1416 Delta
```

This is stored on each student record. It combines standard growth points with the HB1416 bonus.

### 5.6 How reports show Growth

Dashboard **Growth %** uses the **Growth** column (not Total Growth for Quarter):

**Report formula:**

```
Report Growth % = Average(Growth × 100) across qualifying student records
```

**Inclusion rules for Growth averages:**

- STAAR is present  
- Quarter Score is present  
- Subject is **not** BIO, SCIENCE, SOCIAL, or USHIST  

Rounded to **2 decimal places**.

**Example:** A student with Growth = `0.5` stored in the database appears as **50.00%** in reports.

---

## 6. Letter grades (A–F)

For accountability views, the system converts aggregated CS and Growth into **letter grades** using district-configured **Accountability Cut Points** (per campus category).

**Rule:**

```
Letter grade = highest grade (A → B → C → D) whose minimum score is ≤ the aggregated score
If none qualify → F
```

Two separate grades are assigned:

| Grade type | Based on |
|------------|----------|
| **CS Grade** | Aggregated Component Score (STAAR Performance domain) |
| **Growth Grade** | Aggregated Growth % (Academic Growth domain) |

Cut points can be set per district and campus category, optionally per academic year.

---

## 7. What reports exist today

The following are **implemented and live** in the system (using the calculations above):

| Report / API area | What it shows |
|-------------------|---------------|
| **Campus growth metrics** | Average CS and Growth % per campus |
| **Campus category metrics** | Same, grouped by campus category |
| **District overall metrics** | App %, Meet %, Master %, CS, Growth, and A–F grades |
| **Teacher growth metrics** | CS and Growth per teacher (scoped to campus) |
| **Top students / top classrooms** | Ranked lists by CS and Growth |
| **Student growth record detail** | Full calculated fields per student row |

All reports use the **most recent growth sheet upload** for the selected district, academic year, and quarter.

---

## 8. Work completed so far (summary for stakeholders)

| Area | Status |
|------|--------|
| Growth sheet upload (CSV/Excel) | ✅ Live |
| Automatic calculation of App, Meets, Masters, CS | ✅ Live at upload |
| Automatic calculation of performance levels, Delta, Growth, HB1416 | ✅ Live at upload |
| Rawscores-driven cut points (subject/grade/language) | ✅ Live |
| Campus / category / district / teacher rollups | ✅ Live |
| A–F letter grades from accountability cut points | ✅ Live |
| Demographic filters (SPED, eco dis, EB, ethnicity, test language) | ✅ Live |
| Grade and subject filters on reports | ✅ Live |
| District quarters tied to academic year | ✅ Live (quarters can differ by school year) |

---

## 9. Quick reference — all formulas

```
App   = 1 if Quarter Score ≥ Approach cut, else 0
Meets = 1 if Quarter Score ≥ Meet cut, else 0
Masters = 1 if Quarter Score ≥ Master cut, else 0

Component Score = ((App + Meets + Masters) ÷ 3) × 100

Delta = Quarter Performance Level − STAAR Performance Level

Growth (base):
  • STAAR 4–5 and Delta = 0        → 1.0
  • STAAR 1–3 and Delta = 0        → 0.5
  • STAAR 0 and Delta = 0          → 0.0
  • STAAR 0–4 and Delta > 0        → 1.0
  • Bonus: STAAR 0–1 and Quarter 2–5 → +0.25

HB1416 = 1 if STAAR level is 0 or 1, else 0
HB1416 Delta = 0.25 if HB1416 = 1 and Quarter level > 1, else 0

Total Growth for Quarter = Growth + HB1416 Delta

Report CS      = Average(CS)           [STAAR + Quarter Score present, Quarter Score ≠ 0]
Report Growth% = Average(Growth × 100) [STAAR + Quarter Score present; excludes BIO/SCIENCE/SOCIAL/USHIST]
Report App%    = Average(App × 100)
Report Meet%   = Average(Meets × 100)
Report Master% = Average(Masters × 100)
```

---

## 10. Questions stakeholders often ask

**Q: Why is Growth blank for some students?**  
A: Usually because the subject is BIO/SCIENCE/SOCIAL/USHIST, or STAAR/quarter data or Rawscores cut points are missing.

**Q: Why doesn’t Total Growth for Quarter match the Growth % on the dashboard?**  
A: Dashboards average the **Growth** field. **Total Growth for Quarter** adds the HB1416 bonus and is shown on individual student records.

**Q: Can two uploads for the same quarter give different results?**  
A: Reports always use the **latest upload** for that district, year, and quarter. A new upload replaces what reports show.

**Q: Who sets the cut scores?**  
A: District **Rawscores** data and **Accountability Cut Points** (for letter grades). These are configured in the system, not on the growth sheet.

---

## 11. Technical reference (for IT staff)

Implementation: `GrowthSheetUploadService.java`, `GrowthMetricsRepository.java`, `AccountabilityGradeService.java`  
Schema: `StudentGrowthRecords` table in `database/complete_schema.sql`
