export interface ReleaseNotesSection {
  label: string;
  tone: 'added' | 'improved' | 'fixed' | 'security' | 'general';
  items: string[];
}

const TONE_BADGE: Record<ReleaseNotesSection['tone'], string> = {
  added: 'bg-emerald-500/15 text-emerald-300 border-emerald-400/30',
  improved: 'bg-sky-500/15 text-sky-300 border-sky-400/30',
  fixed: 'bg-amber-500/15 text-amber-300 border-amber-400/30',
  security: 'bg-rose-500/15 text-rose-300 border-rose-400/30',
  general: 'bg-white/10 text-[var(--text-primary)] border-white/15',
};

function classifyHeading(heading: string): { label: string; tone: ReleaseNotesSection['tone'] } {
  const h = heading.toLowerCase();
  if (h.includes('security') || h.includes('safety')) return { label: 'Security', tone: 'security' };
  if (h.includes('fix') || h.includes('bug')) return { label: 'Fixed', tone: 'fixed' };
  if (h.includes('improv') || h.includes('chang') || h.includes('perf') || h.includes('updat')) {
    return { label: 'Improved', tone: 'improved' };
  }
  if (h.includes('add') || h.includes('new') || h.includes('feature') || h.includes('highlight')) {
    return { label: "What's New", tone: 'added' };
  }
  return { label: heading.trim() || 'Release Notes', tone: 'general' };
}

function stripInlineMarkdown(text: string): string {
  return text
    .replace(/\*\*(.+?)\*\*/g, '$1')
    .replace(/__(.+?)__/g, '$1')
    .replace(/`([^`]+)`/g, '$1')
    .trim();
}

export function parseReleaseNotes(markdown: string): {
  summary: string | null;
  sections: ReleaseNotesSection[];
} {
  const lines = markdown.replace(/\r\n/g, '\n').split('\n');
  let summary: string | null = null;
  const sections: ReleaseNotesSection[] = [];
  let current: ReleaseNotesSection | null = null;

  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line || line.startsWith('>')) continue;

    const headingMatch = line.match(/^#{1,4}\s+(.+)$/);
    if (headingMatch) {
      const headingText = stripInlineMarkdown(headingMatch[1]);
      if (/^(eight|bynge)\b/i.test(headingText) && sections.length === 0 && !summary) {
        continue;
      }
      const cls = classifyHeading(headingText);
      current = { label: cls.label, tone: cls.tone, items: [] };
      sections.push(current);
      continue;
    }

    const bulletMatch = line.match(/^[-*•]\s+(.+)$/);
    if (bulletMatch) {
      const cleaned = stripInlineMarkdown(bulletMatch[1]);
      if (!cleaned) continue;
      if (!current) {
        current = { label: 'Changes', tone: 'general', items: [] };
        sections.push(current);
      }
      current.items.push(cleaned);
      continue;
    }

    const plain = stripInlineMarkdown(line);
    if (!plain) continue;
    if (!summary && sections.length === 0) {
      summary = plain;
    } else if (current) {
      current.items.push(plain);
    } else {
      current = { label: 'Changes', tone: 'general', items: [plain] };
      sections.push(current);
    }
  }

  return {
    summary,
    sections: sections.filter((s) => s.items.length > 0),
  };
}

export function ReleaseNotesView({ changelog }: { changelog: string }) {
  const parsed = parseReleaseNotes(changelog || 'Bug fixes and performance improvements.');

  return (
    <div className="space-y-4">
      {parsed.summary && (
        <p className="text-xs leading-relaxed text-[var(--text-primary)]">{parsed.summary}</p>
      )}
      {parsed.sections.length === 0 && !parsed.summary && (
        <p className="text-xs text-[var(--text-secondary)]">
          Performance improvements, stability enhancements, and bug fixes.
        </p>
      )}
      {parsed.sections.map((section, idx) => (
        <div key={`${section.label}-${idx}`} className="space-y-2">
          <div className="flex items-center gap-2">
            <span
              className={`px-2 py-0.5 rounded-full text-[10px] font-bold uppercase tracking-wider border ${TONE_BADGE[section.tone]}`}
            >
              {section.label}
            </span>
          </div>
          <ul className="space-y-1.5 pl-4 list-disc text-xs text-[var(--text-secondary)] leading-relaxed">
            {section.items.map((item, i) => (
              <li key={i}>{item}</li>
            ))}
          </ul>
        </div>
      ))}
    </div>
  );
}
