export type NotificationType =
  'TICKET_CREATED' | 'TICKET_REOPENED' | 'SLA_AT_RISK' | 'SLA_BREACHED' | 'IMPORT_COMPLETED';

export type Notification = {
  id: string;
  type: NotificationType;
  ticketId: string | null;
  title: string;
  body: string | null;
  groupKey: string | null;
  read: boolean;
  createdAt: string;
};

export type NotificationPage = {
  content: Notification[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type UnreadCount = {
  unreadCount: number;
};
