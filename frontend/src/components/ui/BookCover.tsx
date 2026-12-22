import { useState } from 'react';
import { BookOpen } from 'lucide-react';
import { cn } from '@/lib/formatters';

interface BookCoverProps {
  title: string;
  author?: string | null;
  coverImageUrl?: string | null;
  size?: 'sm' | 'md' | 'lg';
  className?: string;
}

const SIZE_MAP = {
  sm: 'h-14 w-11 text-[9px]',
  md: 'h-24 w-18 text-[10px]',
  lg: 'h-40 w-28 text-xs',
};

export function BookCover({
  title,
  author,
  coverImageUrl,
  size = 'md',
  className,
}: BookCoverProps) {
  const [imgFailed, setImgFailed] = useState(false);

  if (coverImageUrl && !imgFailed) {
    return (
      <img
        src={coverImageUrl}
        alt={title}
        onError={() => setImgFailed(true)}
        className={cn(
          'shrink-0 rounded-lg object-cover shadow-sm ring-1 ring-slate-900/10',
          SIZE_MAP[size],
          className,
        )}
      />
    );
  }

  return (
    <div
      className={cn(
        'flex shrink-0 flex-col justify-between rounded-lg bg-gradient-to-br from-slate-900 via-blue-950 to-indigo-900 p-2 text-white shadow-md ring-1 ring-white/15',
        SIZE_MAP[size],
        className,
      )}
    >
      <div className="flex items-center justify-between opacity-75">
        <BookOpen className="h-3 w-3 text-amber-300" />
        <span className="text-[7px] font-semibold tracking-wider uppercase">PDR</span>
      </div>
      <div className="line-clamp-3 leading-tight font-bold text-white">{title}</div>
      <div className="truncate text-[8px] text-amber-300/90">{author || 'Pandora Library'}</div>
    </div>
  );
}
