function padTwo(value: number): string {
  return String(value).padStart(2, '0');
}

/**
 * Converts an ISO-8601 timestamp string into a browser-local `YYYY-MM-DDTHH:mm`
 * string suitable for `<input type="datetime-local">`.
 */
export function toDateTimeLocalValue(isoString: string | null | undefined): string {
  if (!isoString) return '';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return '';
  const year = date.getFullYear();
  const month = padTwo(date.getMonth() + 1);
  const day = padTwo(date.getDate());
  const hours = padTwo(date.getHours());
  const minutes = padTwo(date.getMinutes());
  return `${year}-${month}-${day}T${hours}:${minutes}`;
}

/**
 * Converts a `<input type="datetime-local">` value (`YYYY-MM-DDTHH:mm`)
 * into a UTC ISO-8601 string (`OffsetDateTime`) expected by the backend.
 */
export function fromDateTimeLocalValue(localValue: string): string | null {
  const trimmed = localValue.trim();
  if (!trimmed) return null;
  const date = new Date(trimmed);
  if (Number.isNaN(date.getTime())) return null;
  return date.toISOString();
}

/**
 * Normalizes a backend `LocalTime` string (`HH:mm:ss` or `HH:mm`) into `HH:mm`
 * for `<input type="time">`.
 */
export function toTimeInputValue(timeString: string | null | undefined): string {
  if (!timeString) return '';
  const match = /^(\d{2}:\d{2})/.exec(timeString.trim());
  return match ? match[1] : '';
}

export function formatDateTimeDisplay(
  isoString: string | null | undefined,
  fallback = 'Not scheduled'
): string {
  if (!isoString) return fallback;
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return isoString;
  return date.toLocaleString(undefined, {
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function formatDateDisplay(
  dateString: string | null | undefined,
  fallback = 'Not set'
): string {
  if (!dateString) return fallback;
  const parts = /^(\d{4})-(\d{2})-(\d{2})$/.exec(dateString.trim());
  if (!parts) return dateString;
  const localDate = new Date(Number(parts[1]), Number(parts[2]) - 1, Number(parts[3]));
  if (Number.isNaN(localDate.getTime())) return dateString;
  return localDate.toLocaleDateString(undefined, {
    year: 'numeric',
    month: 'short',
    day: '2-digit',
  });
}

export function formatTimeDisplay(
  timeString: string | null | undefined,
  fallback = 'Not set'
): string {
  if (!timeString) return fallback;
  const match = /^(\d{2}):(\d{2})/.exec(timeString.trim());
  if (!match) return timeString;
  return `${match[1]}:${match[2]}`;
}

export function isValidIanaTimezone(timezone: string): boolean {
  const trimmed = timezone.trim();
  if (!trimmed) return false;
  try {
    new Intl.DateTimeFormat(undefined, { timeZone: trimmed });
    return true;
  } catch {
    return false;
  }
}
