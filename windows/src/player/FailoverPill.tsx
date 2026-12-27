import { GlassSurface } from '../components/GlassPrimitives';

export function FailoverPill({ message }: { message: string | null }) {
  if (!message) return null;

  return (
    <div className="absolute top-16 left-1/2 -translate-x-1/2 z-30">
      <GlassSurface radius="pill" className="px-4 py-1.5 text-xs font-medium text-[#FF9F0A] border-[#FF9F0A]/35">
        {message}
      </GlassSurface>
    </div>
  );
}
