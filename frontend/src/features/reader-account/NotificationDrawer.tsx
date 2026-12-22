import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, CheckCheck, Clock, MailCheck } from 'lucide-react';
import { toast } from 'sonner';
import { notificationApi } from '@/api/notification.api';
import { Badge } from '@/components/ui/Badge';
import { Drawer } from '@/components/ui/Modal';
import { EmptyState, ErrorAlert, LoadingRows } from '@/components/ui/States';
import { extractApiError } from '@/lib/error-mapper';
import { cn, formatDateTime } from '@/lib/formatters';
import { queryKeys } from '@/lib/query-keys';
import type { NotificationType } from '@/types/notification';

const TYPE_META: Record<NotificationType, { label: string; variant: 'blue' | 'emerald' | 'amber' | 'rose' | 'indigo' }> = {
  LOAN_CHECKOUT: { label: 'Mượn sách', variant: 'blue' },
  LOAN_RENEWED: { label: 'Gia hạn', variant: 'emerald' },
  DUE_REMINDER: { label: 'Nhắc hạn trả', variant: 'amber' },
  OVERDUE_LOCK_NOTICE: { label: 'Cảnh báo quá hạn', variant: 'rose' },
  PAYMENT_RECEIPT: { label: 'Biên lai thu phạt', variant: 'indigo' },
};

export function NotificationDrawer({
  open,
  onClose,
  patronId,
}: {
  open: boolean;
  onClose: () => void;
  patronId: number;
}) {
  const queryClient = useQueryClient();

  const inboxQuery = useQuery({
    queryKey: queryKeys.notificationInbox(patronId, 0),
    queryFn: () => notificationApi.getInbox(patronId, 0, 30),
    enabled: open && Boolean(patronId),
  });

  const markReadMutation = useMutation({
    mutationFn: (id: number) => notificationApi.markAsRead(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.notificationInbox(patronId, 0) });
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const markAllMutation = useMutation({
    mutationFn: () => notificationApi.markAllAsRead(patronId),
    onSuccess: (res) => {
      toast.success(`Đã đánh dấu đọc ${res.updatedCount} thông báo.`);
      void queryClient.invalidateQueries({ queryKey: queryKeys.notificationInbox(patronId, 0) });
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const unreadCount = inboxQuery.data?.unreadCount ?? 0;

  return (
    <Drawer
      open={open}
      onClose={onClose}
      title="Hộp thư thông báo"
      subtitle={`Thông báo mượn trả, nhắc hạn và biên lai (${unreadCount} chưa đọc)`}
      widthClass="max-w-lg"
    >
      <div className="mb-4 flex items-center justify-between gap-2">
        <span className="text-xs font-semibold text-slate-500">
          Tổng cộng {inboxQuery.data?.totalElements ?? 0} thông báo
        </span>
        {unreadCount > 0 && (
          <button
            type="button"
            disabled={markAllMutation.isPending}
            onClick={() => markAllMutation.mutate()}
            className="inline-flex items-center gap-1.5 rounded-lg bg-blue-50 px-3 py-1.5 text-xs font-semibold text-blue-700 transition hover:bg-blue-100 disabled:opacity-50"
          >
            <CheckCheck className="h-3.5 w-3.5" />
            Đánh dấu đọc tất cả
          </button>
        )}
      </div>

      {inboxQuery.isLoading ? (
        <LoadingRows rows={4} />
      ) : inboxQuery.isError ? (
        <ErrorAlert error={inboxQuery.error} onRetry={() => void inboxQuery.refetch()} />
      ) : !inboxQuery.data || inboxQuery.data.items.length === 0 ? (
        <EmptyState
          icon={<Bell className="h-6 w-6" />}
          title="Chưa có thông báo nào"
          description="Mọi thông báo mượn sách, gia hạn, nhắc sắp đến hạn hoặc biên lai thu phạt sẽ hiển thị tại đây."
        />
      ) : (
        <div className="space-y-3">
          {inboxQuery.data.items.map((item) => {
            const meta = TYPE_META[item.type] ?? { label: item.type, variant: 'slate' as const };
            return (
              <div
                key={item.id}
                onClick={() => {
                  if (!item.isRead) markReadMutation.mutate(item.id);
                }}
                className={cn(
                  'cursor-pointer rounded-2xl border p-4 transition',
                  item.isRead
                    ? 'border-slate-200 bg-white hover:border-slate-300'
                    : 'border-blue-200 bg-blue-50/50 hover:bg-blue-50',
                )}
              >
                <div className="flex items-start justify-between gap-2">
                  <Badge variant={meta.variant} dot={!item.isRead}>
                    {meta.label}
                  </Badge>
                  <span className="inline-flex items-center gap-1 text-[11px] text-slate-500 tabular-nums">
                    <Clock className="h-3 w-3" />
                    {formatDateTime(item.sentAt || item.createdAt)}
                  </span>
                </div>
                <h4 className="mt-2 text-sm font-bold text-slate-900">{item.title}</h4>
                <p className="mt-1 text-xs leading-relaxed text-slate-600">{item.content}</p>
                <div className="mt-2.5 flex items-center justify-between text-[11px] text-slate-400">
                  <span className="inline-flex items-center gap-1">
                    <MailCheck className="h-3 w-3" />
                    Kênh: {item.channel}
                  </span>
                  {!item.isRead ? (
                    <span className="font-semibold text-blue-700">Chạm để đánh dấu đã đọc</span>
                  ) : (
                    <span>Đã đọc</span>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </Drawer>
  );
}
