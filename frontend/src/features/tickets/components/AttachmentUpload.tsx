import { Loader2, Paperclip, Upload } from 'lucide-react';
import { useCallback, useRef, useState } from 'react';
import { Button } from '@/components/ui/button';
import { isApiError } from '@/lib/api/apiError';
import { tr } from '@/lib/i18n';
import { FormAlert } from './fields';

const MAX_FILE_SIZE = 10 * 1024 * 1024;
const ALLOWED_TYPES = [
  'image/png',
  'image/jpeg',
  'image/gif',
  'image/webp',
  'application/pdf',
  'text/plain',
  'text/csv',
  'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
];

type AttachmentUploadProps = {
  onUpload: (file: File) => Promise<void>;
  disabled?: boolean;
};

export function AttachmentUpload({ onUpload, disabled }: AttachmentUploadProps) {
  const inputRef = useRef<HTMLInputElement>(null);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const upload = useCallback(
    async (file: File) => {
      if (file.size > MAX_FILE_SIZE) {
        setError(tr('File is too large. Maximum size is 10 MB.'));
        return;
      }
      if (!ALLOWED_TYPES.includes(file.type) && file.type !== '') {
        setError(tr('This file type is not supported.'));
        return;
      }
      setError(null);
      setUploading(true);
      try {
        await onUpload(file);
      } catch (failure) {
        setError(
          isApiError(failure) ? (failure.detail ?? failure.title) : 'Upload failed. Try again.',
        );
      } finally {
        setUploading(false);
        if (inputRef.current) inputRef.current.value = '';
      }
    },
    [onUpload],
  );

  const handleChange = () => {
    const files = inputRef.current?.files;
    const first = files !== undefined && files !== null && files.length > 0 ? files[0] : undefined;
    if (first !== undefined) void upload(first);
  };

  return (
    <div className="flex flex-col gap-2">
      {error !== null ? <FormAlert>{error}</FormAlert> : null}
      <div className="flex items-center gap-2">
        <input
          ref={inputRef}
          type="file"
          accept={ALLOWED_TYPES.join(',')}
          onChange={handleChange}
          className="sr-only"
          id="attachment-upload"
          aria-label={tr('Choose file to attach')}
          disabled={disabled ?? uploading}
        />
        <Button
          type="button"
          variant="secondary"
          size="sm"
          disabled={disabled ?? uploading}
          onClick={() => inputRef.current?.click()}
        >
          {uploading ? (
            <Loader2 aria-hidden="true" className="size-4 animate-spin" />
          ) : (
            <Upload aria-hidden="true" className="size-4" />
          )}
          {uploading ? tr('Uploading…') : tr('Attach file')}
        </Button>
        <span className="text-xs text-muted-foreground">
          <Paperclip aria-hidden="true" className="mr-0.5 inline size-3" />
          {tr('Max 10 MB. Images, PDF, text, Excel, Word.')}
        </span>
      </div>
    </div>
  );
}
