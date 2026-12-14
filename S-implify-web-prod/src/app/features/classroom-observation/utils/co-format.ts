/** Small formatting helpers shared by the Classroom Observation pages. */

export function fmtAvg(v: number | null | undefined, digits = 2): string {
    return v == null ? '—' : v.toFixed(digits);
}

export function fmtPct(v: number | null | undefined, digits = 0): string {
    return v == null ? '—' : `${v.toFixed(digits)}%`;
}

export function fmtDate(s: string | null | undefined): string {
    if (!s) return '—';
    const d = new Date(s.length <= 10 ? `${s}T00:00:00` : s);
    return Number.isNaN(d.getTime())
        ? s
        : d.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
}

export function fmtShortDate(s: string | null | undefined): string {
    if (!s) return '—';
    const d = new Date(s.length <= 10 ? `${s}T00:00:00` : s);
    return Number.isNaN(d.getTime()) ? s : d.toLocaleDateString('en-US', { month: 'short', day: 'numeric' });
}

export function initials(name: string | null | undefined): string {
    return (name ?? '')
        .split(/\s+/)
        .filter(Boolean)
        .slice(0, 2)
        .map((p) => p[0])
        .join('')
        .toUpperCase();
}

export function gradeLabel(g: string | null | undefined): string {
    if (!g) return '—';
    return g === 'K' ? 'Kindergarten' : `Grade ${g}`;
}

export function deltaText(d: number | null | undefined): string {
    if (d == null) return '—';
    return `${d >= 0 ? '+' : '−'}${Math.abs(d).toFixed(2)}`;
}

/** Sum of a numeric map (distribution counts). */
export function sumValues(map: Record<string, number> | null | undefined): number {
    return Object.values(map ?? {}).reduce((a, b) => a + b, 0);
}
