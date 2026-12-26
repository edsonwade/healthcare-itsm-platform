import { ListPlus, Zap } from 'lucide-react';
import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { PageHeader } from '@/components/common';
import { Button } from '@/components/ui/button';
import { tr } from '@/lib/i18n';
import { useCanWrite, useCategories, useRegisterTicket, useTags, useUserTimeZone } from '../api';
import { TicketForm } from '../components/TicketForm';
import { emptyFormValues, toRegisterRequest } from '../schemas';

/**
 * Ticket registration (Doc §3.2). Quick register (shortcut `N`) asks only for the four required
 * fields; "More fields" switches to the full form (`?mode=full`) keeping what was typed.
 */
export function TicketRegisterPage() {
  const [params, setParams] = useSearchParams();
  const full = params.get('mode') === 'full';
  const navigate = useNavigate();
  const timeZone = useUserTimeZone();
  const canWrite = useCanWrite();
  const registerTicket = useRegisterTicket();
  const categories = useCategories();
  const tags = useTags();
  // Computed once: "now" must not move while the analyst types.
  const [defaults] = useState(() => emptyFormValues(new Date(), timeZone));

  const setMode = (mode: 'quick' | 'full') =>
    setParams(mode === 'full' ? { mode: 'full' } : {}, { replace: true });

  return (
    <div className="flex max-w-3xl flex-col gap-6 pt-3">
      <PageHeader
        title="Register ticket"
        description={
          full
            ? 'All ticket details. Only the starred fields are required.'
            : 'Quick register: the four fields needed to start tracking an EasyVista ticket.'
        }
      />
      {canWrite ? (
        <div className="glass-panel p-5">
          <TicketForm
            mode="register"
            variant={full ? 'full' : 'quick'}
            defaultValues={defaults}
            timeZone={timeZone}
            categories={categories.data}
            tags={tags.data}
            submitLabel="Register ticket"
            onCancel={() => void navigate('/tickets')}
            submit={async (values) => {
              const ticket = await registerTicket.mutateAsync(toRegisterRequest(values, timeZone));
              await navigate(`/tickets/${ticket.id}`, { replace: true });
            }}
            footer={
              <Button
                variant="ghost"
                className="ml-auto"
                onClick={() => setMode(full ? 'quick' : 'full')}
              >
                {full ? (
                  <>
                    <Zap aria-hidden="true" className="size-4" />
                    {tr('Quick register')}
                  </>
                ) : (
                  <>
                    <ListPlus aria-hidden="true" className="size-4" />
                    {tr('More fields')}
                  </>
                )}
              </Button>
            }
          />
        </div>
      ) : (
        <p role="alert" className="text-sm text-muted-foreground">
          {tr('Your role is read-only: you cannot register tickets.')}
        </p>
      )}
    </div>
  );
}
