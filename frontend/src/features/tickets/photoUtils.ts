import type { TicketAttachment } from './types';

const IMAGE_TYPES = new Set(['image/png', 'image/jpeg']);

export function isPhotoAttachment(attachment: TicketAttachment): boolean {
  return IMAGE_TYPES.has(attachment.contentType);
}
