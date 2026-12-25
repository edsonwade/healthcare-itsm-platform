import { useState } from 'react';
import { useNavigate } from 'react-router';
import { isApiError } from '@/lib/api/apiError';
import { useCreateArticleFromTicket } from './api';

/** Creates a draft from a resolved ticket and opens it in the editor, to review before publishing. */
export function useStartArticle() {
  const navigate = useNavigate();
  const create = useCreateArticleFromTicket();
  const [error, setError] = useState<string | null>(null);

  const start = async (ticketId: string) => {
    setError(null);
    try {
      const article = await create.mutateAsync(ticketId);
      await navigate(`/knowledge/${article.id}/edit`);
    } catch (failure) {
      setError(
        isApiError(failure)
          ? (failure.detail ?? failure.title)
          : 'The article could not be created. Try again.',
      );
    }
  };

  return { start, error, pending: create.isPending };
}
