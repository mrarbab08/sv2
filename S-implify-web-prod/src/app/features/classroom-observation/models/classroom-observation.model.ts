/** Types mirroring the Classroom Observation API (com.simplify.dto.observation). */

export type ObservationStatus = 'Draft' | 'Submitted';

export interface RubricLevel {
    score: number;
    descriptors: string[];
}

export interface ObservationQuestion {
    questionId: number;
    questionKey: string;
    name: string;
    prompt: string;
    helpText: string | null;
    required: boolean;
    active: boolean;
    levels: RubricLevel[];
}

export interface ObservationSection {
    sectionId: number;
    sectionKey: string;
    domainCode: string;
    name: string;
    alignment: string | null;
    guidingQuestion: string | null;
    questions: ObservationQuestion[];
}

export interface ObservationTemplate {
    templateId: number;
    templateKey: string;
    name: string;
    shortName: string;
    subject: string;
    lessonType: string;
    grades: string[];
    source: string | null;
    status: string;
    version: number;
    sections: ObservationSection[];
}

export interface DomainScore {
    avg: number | null;
    pct: number | null;
    n: number;
}

export interface IndicatorScore {
    name: string;
    domainCode: string;
    avg: number | null;
    n: number;
}

export interface ObservationScore {
    average: number | null;
    pct: number | null;
    ratings: number;
    observations: number;
    domains: Record<string, DomainScore>;
    indicators: IndicatorScore[];
    distribution: Record<string, number>;
}

export interface ObservationRating {
    questionId: number;
    questionName: string;
    domainCode: string;
    indicatorName: string;
    rating: number | null;
    comment: string | null;
}

export interface Observation {
    observationId: number;
    districtId: number;
    academicYearId: number;
    quarterCode: string;
    campusId: number | null;
    campusName: string | null;
    teacherId: number;
    teacherName: string | null;
    observerUserId: number;
    observerName: string | null;
    templateId: number;
    templateName: string | null;
    templateShortName: string | null;
    templateVersion: number;
    subject: string | null;
    gradeCode: string | null;
    observationDate: string;
    status: ObservationStatus;
    notes: string | null;
    praise: string | null;
    areaOfGrowth: string | null;
    nextActionStep: string | null;
    previousActionStep: string | null;
    submittedAt: string | null;
    createdAt: string;
    updatedAt: string;
    score: ObservationScore;
    ratings: ObservationRating[];
}

export interface ObservationTeacher {
    teacherId: number;
    teacherIdExternal: string;
    name: string;
    campusId: number | null;
    campusCode: string | null;
    campusName: string | null;
    subject: string | null;
    gradeCode: string | null;
    observations: number;
    lastObservationDate: string | null;
}

export interface CampusStat {
    campusId: number;
    campusCode: string;
    campusName: string;
    observations: number;
    teachersObserved: number;
    teachersTotal: number;
    average: number | null;
    pct: number | null;
}

export interface TeacherStat {
    teacherId: number;
    name: string;
    campusCode: string | null;
    campusName: string | null;
    observations: number;
    average: number | null;
    pct: number | null;
    lastObservationDate: string | null;
}

export interface TrendPoint {
    periodStart: string;
    average: number | null;
    observations: number;
    ratings: number;
}

export interface ObservationAnalytics {
    observations: number;
    teachersObserved: number;
    teachersTotal: number;
    ratings: number;
    average: number | null;
    pct: number | null;
    domains: Record<string, DomainScore>;
    indicators: IndicatorScore[];
    distribution: Record<string, number>;
    campuses: CampusStat[];
    teachers: TeacherStat[];
    trend: TrendPoint[];
    recent: Observation[];
}

export interface TeacherObservationAnalytics {
    teacherId: number;
    teacherName: string | null;
    campusCode: string | null;
    campusName: string | null;
    subject: string | null;
    gradeCode: string | null;
    observations: number;
    ratings: number;
    average: number | null;
    pct: number | null;
    domains: Record<string, DomainScore>;
    indicators: IndicatorScore[];
    distribution: Record<string, number>;
    history: Observation[];
    trend: TrendPoint[];
    previousAverage: number | null;
    growthDelta: number | null;
}

export interface ObservationRatingInput {
    questionId: number;
    rating: number | null;
    comment?: string | null;
}

export interface ObservationRequest {
    districtId: number;
    academicYearId: number;
    quarterCode: string;
    campusId?: number | null;
    teacherId: number;
    observerUserId: number;
    templateId: number;
    subject?: string | null;
    gradeCode?: string | null;
    observationDate: string;
    status: ObservationStatus;
    notes?: string | null;
    praise?: string | null;
    areaOfGrowth?: string | null;
    nextActionStep?: string | null;
    previousActionStep?: string | null;
    ratings: ObservationRatingInput[];
}

export interface ObservationCampus {
    campusId: number;
    campusCode: string;
    campusName: string;
    districtId: number;
    isActive: boolean;
}

/** Domain display metadata (codes come from the instruments). */
export const OBS_DOMAINS: Array<{ key: string; label: string; short: string; color: string; bg: string }> = [
    { key: 'LE', label: 'Learning Environment', short: 'Learning Environment', color: '#0E9F8E', bg: '#E3F5F2' },
    { key: 'ID', label: 'Instructional Delivery', short: 'Instructional Delivery', color: '#5B3DF5', bg: '#EDEAFE' },
    { key: 'MR', label: 'Monitoring & Responding', short: 'Monitoring & Responding', color: '#C76A04', bg: '#FDF1E1' },
];

export const OBS_SCALE = [
    { score: 0, short: 'N/A', label: 'Not Observed' },
    { score: 1, short: '1', label: 'Rarely / Seldom' },
    { score: 2, short: '2', label: 'Sometimes / Occasionally' },
    { score: 3, short: '3', label: 'Frequently / Almost Always' },
    { score: 4, short: '4', label: 'Always / Consistently' },
];

export function obsBand(avg: number | null): { label: string; cls: string } {
    if (avg == null) return { label: 'No data', cls: 'badge-outline-dark' };
    if (avg < 2) return { label: 'Needs support', cls: 'badge-outline-danger' };
    if (avg < 2.75) return { label: 'Developing', cls: 'badge-outline-warning' };
    if (avg < 3.5) return { label: 'Proficient', cls: 'badge-outline-primary' };
    return { label: 'Exemplary', cls: 'badge-outline-success' };
}

export function domainMeta(code: string) {
    return OBS_DOMAINS.find((d) => d.key === code) ?? { key: code, label: code, short: code, color: '#5D6385', bg: '#F1F2F7' };
}
