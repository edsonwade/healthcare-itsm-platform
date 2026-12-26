import { Eye, Pencil } from 'lucide-react';
import {
  forwardRef,
  useCallback,
  useId,
  useState,
  type ClipboardEvent,
  type TextareaHTMLAttributes,
} from 'react';
import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { MarkdownPreview } from './MarkdownPreview';

type MarkdownEditorProps = Omit<TextareaHTMLAttributes<HTMLTextAreaElement>, 'children'> & {
  label: string;
  error?: string | undefined;
  hint?: string | undefined;
  required?: boolean | undefined;
  onImagePaste?: (file: File) => void;
};

export const MarkdownEditor = forwardRef<HTMLTextAreaElement, MarkdownEditorProps>(
  function MarkdownEditor(
    { label, error, hint, required, className, onImagePaste, value, id, ...props },
    ref,
  ) {
    const [tab, setTab] = useState<'write' | 'preview'>('write');
    const generated = useId();
    const editorId = id ?? generated;
    const hintId = `${editorId}-hint`;
    const errorId = `${editorId}-error`;
    const t = useT();

    const describedBy =
      [hint !== undefined ? hintId : null, error !== undefined ? errorId : null]
        .filter((v) => v !== null)
        .join(' ') || undefined;

    const handlePaste = useCallback(
      (event: ClipboardEvent<HTMLTextAreaElement>) => {
        if (onImagePaste === undefined) return;
        const items = event.clipboardData.items;
        for (let i = 0; i < items.length; i++) {
          const item = items[i] as DataTransferItem | undefined;
          if (item !== undefined && item.type.startsWith('image/')) {
            event.preventDefault();
            const file = item.getAsFile();
            if (file !== null) onImagePaste(file);
            return;
          }
        }
      },
      [onImagePaste],
    );

    const textValue = typeof value === 'string' ? value : '';

    return (
      <div className="flex flex-col gap-1.5">
        <label htmlFor={editorId} className="text-sm font-medium text-foreground">
          {t(label)}
          {required === true ? (
            <span aria-hidden="true" className="ml-0.5 text-destructive">
              *
            </span>
          ) : null}
        </label>

        <div
          role="tablist"
          aria-label={t('Editor mode')}
          className="flex gap-1 border-b border-border pb-1"
        >
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'write'}
            onClick={() => setTab('write')}
            className={cn(
              'inline-flex items-center gap-1 rounded-lg px-2.5 py-1 text-xs font-medium',
              tab === 'write'
                ? 'bg-accent text-accent-foreground'
                : 'text-muted-foreground hover:text-foreground',
            )}
          >
            <Pencil aria-hidden="true" className="size-3" />
            {t('Write')}
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'preview'}
            onClick={() => setTab('preview')}
            className={cn(
              'inline-flex items-center gap-1 rounded-lg px-2.5 py-1 text-xs font-medium',
              tab === 'preview'
                ? 'bg-accent text-accent-foreground'
                : 'text-muted-foreground hover:text-foreground',
            )}
          >
            <Eye aria-hidden="true" className="size-3" />
            {t('Preview')}
          </button>
        </div>

        {tab === 'write' ? (
          <textarea
            ref={ref}
            id={editorId}
            aria-invalid={error !== undefined}
            aria-required={required}
            {...(describedBy !== undefined ? { 'aria-describedby': describedBy } : {})}
            value={value}
            onPaste={handlePaste}
            className={cn(
              'min-h-32 rounded-xl border bg-card px-3 py-2 text-sm text-foreground',
              'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background',
              'disabled:opacity-60',
              error !== undefined ? 'border-destructive' : 'border-input',
              className,
            )}
            {...props}
          />
        ) : (
          <div
            className={cn('min-h-32 rounded-xl border border-input bg-card px-3 py-2', className)}
          >
            <MarkdownPreview source={textValue} />
          </div>
        )}

        {hint !== undefined ? (
          <p id={hintId} className="text-xs text-muted-foreground">
            {t(hint)}
          </p>
        ) : null}
        {error !== undefined ? (
          <p id={errorId} className="text-xs font-medium text-destructive">
            {t(error)}
          </p>
        ) : null}
        {tab === 'write' ? (
          <p className="text-xs text-muted-foreground">
            {t(
              'Supports **bold**, *italic*, `code`, headers, lists and [links](url). Paste an image to attach it.',
            )}
          </p>
        ) : null}
      </div>
    );
  },
);
