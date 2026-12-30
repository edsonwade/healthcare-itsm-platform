import { Loader2, ScanText, X, ZoomIn, ZoomOut } from 'lucide-react';
import { useCallback, useRef, useState } from 'react';
import { Button } from '@/components/ui/button';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { useExtractAttachmentText, useUpdateAttachmentMetadata } from '../api';
import type { TicketAttachment } from '../types';

const IMAGE_TYPES = new Set(['image/png', 'image/jpeg']);
const MIN_ZOOM = 0.5;
const MAX_ZOOM = 4;
const ZOOM_STEP = 0.5;

type Props = {
  ticketId: string;
  attachment: TicketAttachment;
  imageUrl: string;
  canWrite: boolean;
  onClose: () => void;
};

export function PhotoViewer({ ticketId, attachment, imageUrl, canWrite, onClose }: Props) {
  const [zoom, setZoom] = useState(1);
  const [app, setApp] = useState(attachment.affectedApplication ?? '');
  const [screen, setScreen] = useState(attachment.screenLabel ?? '');
  const [text, setText] = useState(attachment.extractedText ?? '');
  const [saved, setSaved] = useState(false);
  const imgRef = useRef<HTMLDivElement>(null);

  const extract = useExtractAttachmentText(ticketId);
  const update = useUpdateAttachmentMetadata(ticketId);

  const isImage = IMAGE_TYPES.has(attachment.contentType);

  const zoomIn = useCallback(() => setZoom((z) => Math.min(z + ZOOM_STEP, MAX_ZOOM)), []);
  const zoomOut = useCallback(() => setZoom((z) => Math.max(z - ZOOM_STEP, MIN_ZOOM)), []);

  const handleExtract = async () => {
    const result = await extract.mutateAsync(attachment.id);
    setText(result.extractedText);
  };

  const handleSave = async () => {
    await update.mutateAsync({
      attachmentId: attachment.id,
      affectedApplication: app || null,
      screenLabel: screen || null,
      extractedText: text || null,
    });
    setSaved(true);
    setTimeout(() => setSaved(false), 2000);
  };

  if (!isImage) {
    return null;
  }

  return (
    <div className="glass-panel flex flex-col gap-4 p-4">
      <div className="flex items-center justify-between">
        <h3 className="text-sm font-semibold text-foreground">{tr('Photo details')}</h3>
        <button
          type="button"
          onClick={onClose}
          className="rounded p-1 text-muted-foreground hover:text-foreground"
          aria-label={tr('Close photo viewer')}
        >
          <X className="size-4" />
        </button>
      </div>

      {/* Zoom controls and image */}
      <div className="flex items-center gap-2">
        <Button variant="ghost" size="sm" onClick={zoomOut} disabled={zoom <= MIN_ZOOM}>
          <ZoomOut className="size-4" />
        </Button>
        <span className="min-w-[3rem] text-center text-xs text-muted-foreground">
          {Math.round(zoom * 100)}%
        </span>
        <Button variant="ghost" size="sm" onClick={zoomIn} disabled={zoom >= MAX_ZOOM}>
          <ZoomIn className="size-4" />
        </Button>
      </div>
      <div
        ref={imgRef}
        className="overflow-auto rounded border border-border bg-black/5 dark:bg-white/5"
        style={{ maxHeight: '400px' }}
      >
        <img
          src={imageUrl}
          alt={attachment.fileName}
          className="block"
          style={{ transform: `scale(${zoom})`, transformOrigin: 'top left' }}
        />
      </div>

      {/* Metadata fields (AC-2) */}
      {canWrite ? (
        <div className="flex flex-col gap-3">
          <label className="flex flex-col gap-1">
            <span className="text-xs font-medium text-muted-foreground">{tr('Application')}</span>
            <input
              type="text"
              value={app}
              onChange={(e) => setApp(e.target.value)}
              maxLength={255}
              className={cn(
                'rounded border border-border bg-background px-2 py-1 text-sm text-foreground',
                'focus:outline-none focus:ring-1 focus:ring-ring',
              )}
              placeholder={tr('e.g. SAP, EasyVista, Outlook')}
            />
          </label>
          <label className="flex flex-col gap-1">
            <span className="text-xs font-medium text-muted-foreground">{tr('Screen')}</span>
            <input
              type="text"
              value={screen}
              onChange={(e) => setScreen(e.target.value)}
              maxLength={255}
              className={cn(
                'rounded border border-border bg-background px-2 py-1 text-sm text-foreground',
                'focus:outline-none focus:ring-1 focus:ring-ring',
              )}
              placeholder={tr('e.g. Login page, Dashboard')}
            />
          </label>

          {/* OCR extract text (AC-3) */}
          <div className="flex flex-col gap-1">
            <div className="flex items-center gap-2">
              <span className="text-xs font-medium text-muted-foreground">
                {tr('Extracted text')}
              </span>
              <Button
                variant="ghost"
                size="sm"
                onClick={() => void handleExtract()}
                disabled={extract.isPending}
              >
                {extract.isPending ? (
                  <Loader2 className="size-3 animate-spin" />
                ) : (
                  <ScanText className="size-3" />
                )}
                <span className="ml-1 text-xs">{tr('Read text')}</span>
              </Button>
            </div>
            {extract.isError ? (
              <p className="text-xs text-destructive">{tr('Text extraction failed')}</p>
            ) : null}
            <textarea
              value={text}
              onChange={(e) => setText(e.target.value)}
              rows={4}
              className={cn(
                'rounded border border-border bg-background px-2 py-1 text-xs font-mono text-foreground',
                'focus:outline-none focus:ring-1 focus:ring-ring',
              )}
              placeholder={tr('Click "Read text" to extract, then review and confirm')}
            />
          </div>

          <div className="flex items-center gap-2">
            <Button
              variant="primary"
              size="sm"
              onClick={() => void handleSave()}
              disabled={update.isPending}
            >
              {update.isPending ? <Loader2 className="size-3 animate-spin" /> : null}
              {tr('Confirm')}
            </Button>
            {saved ? (
              <span className="text-xs text-green-600 dark:text-green-400">{tr('Saved')}</span>
            ) : null}
            {update.isError ? (
              <span className="text-xs text-destructive">{tr('Could not save')}</span>
            ) : null}
          </div>
        </div>
      ) : (
        <div className="flex flex-col gap-2 text-sm text-muted-foreground">
          {attachment.affectedApplication ? (
            <p>
              <span className="font-medium">{tr('Application')}:</span>{' '}
              {attachment.affectedApplication}
            </p>
          ) : null}
          {attachment.screenLabel ? (
            <p>
              <span className="font-medium">{tr('Screen')}:</span> {attachment.screenLabel}
            </p>
          ) : null}
          {attachment.extractedText ? (
            <div>
              <p className="font-medium">{tr('Extracted text')}:</p>
              <pre className="mt-1 whitespace-pre-wrap rounded bg-muted p-2 text-xs">
                {attachment.extractedText}
              </pre>
            </div>
          ) : null}
        </div>
      )}
    </div>
  );
}
