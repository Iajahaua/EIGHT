export function resolveDoubleClickSeekSide(
  clientX: number,
  rect: Pick<DOMRect, 'left' | 'width'>
): 'left' | 'right' {
  const midpoint = rect.left + rect.width / 2;
  return clientX < midpoint ? 'left' : 'right';
}

export function clampVolume(vol: number): number {
  return Math.max(0, Math.min(150, Math.round(vol)));
}

export function clampBrightnessOffset(offset: number): number {
  return Math.max(-0.45, Math.min(0.45, offset));
}

export function formatPlayerTime(totalSeconds: number): string {
  const sec = Math.max(0, Math.floor(totalSeconds));
  const h = Math.floor(sec / 3600);
  const m = Math.floor((sec % 3600) / 60);
  const s = sec % 60;
  if (h > 0) {
    return `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  }
  return `${m}:${String(s).padStart(2, '0')}`;
}
