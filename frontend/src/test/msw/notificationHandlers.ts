import { http as rest, HttpResponse } from 'msw';

const apiUrl = (path: string) => `*/api/v1${path}`;

type PageResponse<T> = {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export function noNotificationsHandler() {
  return [
    rest.get(apiUrl('/notifications'), () =>
      HttpResponse.json<PageResponse<never>>({
        content: [],
        page: 0,
        size: 20,
        totalElements: 0,
        totalPages: 0,
      }),
    ),
    rest.get(apiUrl('/notifications/unread-count'), () => HttpResponse.json({ unreadCount: 0 })),
  ];
}
