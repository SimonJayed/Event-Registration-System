import {
  ArrowLeft,
  ArrowRight,
  Calendar,
  Camera,
  Check,
  Clock,
  Copy,
  Download,
  Eye,
  EyeOff,
  Lock,
  LogOut,
  MapPin,
  Menu,
  MoreVertical,
  Pencil,
  Plus,
  QrCode,
  RotateCcw,
  Search,
  Ticket,
  User,
  Users,
  X,
  type LucideProps,
} from 'lucide-react'

export type IconName =
  | 'calendar'
  | 'pin'
  | 'ticket'
  | 'search'
  | 'lock'
  | 'user'
  | 'check'
  | 'clock'
  | 'copy'
  | 'eye'
  | 'eye-off'
  | 'arrow-left'
  | 'arrow-right'
  | 'logout'
  | 'menu'
  | 'more-vertical'
  | 'people'
  | 'close'
  | 'plus'
  | 'pencil'
  | 'download'
  | 'qr-code'
  | 'camera'
  | 'undo'

const ICON_MAP = {
  calendar: Calendar,
  pin: MapPin,
  ticket: Ticket,
  search: Search,
  lock: Lock,
  user: User,
  check: Check,
  clock: Clock,
  copy: Copy,
  eye: Eye,
  'eye-off': EyeOff,
  'arrow-left': ArrowLeft,
  'arrow-right': ArrowRight,
  logout: LogOut,
  menu: Menu,
  'more-vertical': MoreVertical,
  people: Users,
  close: X,
  plus: Plus,
  pencil: Pencil,
  download: Download,
  'qr-code': QrCode,
  camera: Camera,
  undo: RotateCcw,
} as const

export function Icon({
  name,
  size = 18,
  strokeWidth = 1.85,
  ...props
}: LucideProps & { name: IconName }) {
  const Component = ICON_MAP[name]
  return <Component aria-hidden="true" size={size} strokeWidth={strokeWidth} {...props} />
}
