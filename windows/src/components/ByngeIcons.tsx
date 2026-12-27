import type { SVGProps } from 'react';
import eightBrandMark from '../assets/eight_brand_mark.png';
export {
  AlertTriangle,
  ArrowLeft,
  ArrowRight,
  Bookmark,
  Calendar,
  Check,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  Clock,
  Copy,
  Crop,
  Download,
  ExternalLink,
  Eye,
  EyeOff,
  FastForward,
  Film,
  FolderOpen,
  Gauge,
  Globe,
  HardDrive,
  Headphones,
  Heart,
  History,
  Home,
  Info,
  KeyRound,
  Layers,
  ListPlus,
  Maximize2,
  Minimize2,
  Minus,
  Monitor,
  Moon,
  MoreVertical,
  Pause,
  PictureInPicture2,
  Play,
  Plus,
  RefreshCw,
  RotateCcw,
  Search,
  Settings,
  Shield,
  SkipBack,
  SkipForward,
  Sliders,
  Sparkles,
  Square,
  Star,
  Subtitles,
  Terminal,
  Trash2,
  Tv,
  User,
  Volume2,
  VolumeX,
  WifiOff,
  Wrench,
  X,
  Zap,
} from 'lucide-react';

type IconProps = SVGProps<SVGSVGElement> & { size?: number };

export function SkipBack10Icon({ size = 24, ...props }: IconProps) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.9} strokeLinecap="round" strokeLinejoin="round" {...props}>
      <path d="M5.5,16.75 A7.5,7.5 0 1 0 12,5.5" />
      <path d="M14.4,3.1 L11.7,5.5 L14.4,7.9" />
      <path d="M8.7,11.6 L10.0,10.8 V16.1" strokeWidth={1.5} />
      <path d="M14.3,10.8 A1.65,2.65 0 1 0 14.3,16.1 A1.65,2.65 0 1 0 14.3,10.8 Z" strokeWidth={1.5} />
    </svg>
  );
}

export function SkipForward10Icon({ size = 24, ...props }: IconProps) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.9} strokeLinecap="round" strokeLinejoin="round" {...props}>
      <path d="M18.5,16.75 A7.5,7.5 0 1 1 12,5.5" />
      <path d="M9.6,3.1 L12.3,5.5 L9.6,7.9" />
      <path d="M8.7,11.6 L10.0,10.8 V16.1" strokeWidth={1.5} />
      <path d="M14.3,10.8 A1.65,2.65 0 1 0 14.3,16.1 A1.65,2.65 0 1 0 14.3,10.8 Z" strokeWidth={1.5} />
    </svg>
  );
}

export function LockClosedIcon({ size = 22, ...props }: IconProps) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.9} strokeLinecap="round" strokeLinejoin="round" {...props}>
      <rect x="4.5" y="10.5" width="15" height="10" rx="2.5" />
      <path d="M8 10.5V7.5a4 4 0 0 1 8 0v3" />
      <circle cx="12" cy="15.5" r="1.2" fill="currentColor" stroke="none" />
    </svg>
  );
}

export function LockUnlockedIcon({ size = 22, ...props }: IconProps) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.9} strokeLinecap="round" strokeLinejoin="round" {...props}>
      <rect x="4.5" y="10.5" width="15" height="10" rx="2.5" />
      <path d="M8 10.5V7.5a4 4 0 0 1 7.6-1.7" />
      <circle cx="12" cy="15.5" r="1.2" fill="currentColor" stroke="none" />
    </svg>
  );
}

export function FhdBadgeIcon({ size = 22, ...props }: IconProps) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.6} strokeLinecap="round" strokeLinejoin="round" {...props}>
      <rect x="2.5" y="6" width="19" height="12" rx="2" />
      <path d="M6 14.5V9.5H8.8M6 12H8.2M10.7 9.5V14.5M13.5 9.5V14.5M10.7 12H13.5M15.6 9.5H17.2A1.8 2.5 0 0 1 17.2 14.5H15.6Z" strokeWidth={1.45} />
    </svg>
  );
}

export function DockPanelIcon({ size = 22, ...props }: IconProps) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.9} strokeLinecap="round" strokeLinejoin="round" {...props}>
      <rect x="3" y="4.5" width="18" height="15" rx="2.5" />
      <path d="M14.5 4.5v15" />
    </svg>
  );
}

export function ByngeEmblem({ size = 20 }: { size?: number }) {
  return (
    <img
      src={eightBrandMark}
      alt="EIGHT emblem"
      width={size}
      height={size}
      className="rounded-[6px] object-contain shrink-0 mix-blend-screen"
      style={{ width: size, height: size }}
    />
  );
}
