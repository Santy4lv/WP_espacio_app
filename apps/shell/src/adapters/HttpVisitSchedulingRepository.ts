import { GatewayClient, GatewayHttpError } from "./GatewayClient";
import type {
  VisitSchedulingRepository,
  VisitSchedulingRequest,
  VisitSchedulingResult,
  VisitSchedulingStatus,
} from "../ports/VisitSchedulingRepository";
import { useShellStore } from "../stores/useShellStore";

/**
 * Backend request contract for `POST /api/v1/visits` (`ScheduleVisitRequest`).
 */
export interface ScheduleVisitRequestPayload {
  /** Existing property UUID. */
  propertyId: string;
  /** Optional authenticated tenant/visitor identifier. */
  tenantId?: string;
  /** Full name of the visitor. */
  visitorName: string;
  /** Slot start timestamp in ISO-8601 Instant format. */
  slotStartAt: string;
  /** Slot end timestamp in ISO-8601 Instant format. */
  slotEndAt: string;
  /** Consolidated notes including visitor contact metadata. */
  notes?: string;
}

/**
 * Backend response contract returned by `POST /api/v1/visits` (`VisitResponse`).
 */
export interface ScheduleVisitApiResponse {
  visitId: string;
  propertyId?: string;
  tenantId?: string;
  visitorName?: string;
  slotStartAt?: string;
  slotEndAt?: string;
  notes?: string;
  status?: string;
  lockExpiresAt?: string;
  createdAt?: string;
  audit?: {
    userId?: string;
    createdAt?: string;
    updatedAt?: string;
    updatedBy?: string;
    recordStatus?: string;
    deletedAt?: string | null;
  };
}

/**
 * Converts a calendar date (`YYYY-MM-DD`) and time slot (`HH:mm-HH:mm`) into
 * deterministic ISO-8601 UTC `Instant` timestamps (`slotStartAt`, `slotEndAt`).
 *
 * @param visitDate - Calendar date in `YYYY-MM-DD` format.
 * @param timeSlot - Time range in `HH:mm-HH:mm` format.
 * @returns Tuple-like object with `slotStartAt` and `slotEndAt` ISO-8601 strings.
 * @throws Error when `timeSlot` does not match `HH:mm-HH:mm` or produces an invalid date.
 */
export function toVisitSlotInstants(
  visitDate: string,
  timeSlot: string
): { slotStartAt: string; slotEndAt: string } {
  const parts = timeSlot.split("-");
  if (parts.length !== 2) {
    throw new Error(`Invalid time slot format: ${timeSlot}`);
  }

  const [startTime, endTime] = parts.map((part) => part.trim());
  const startDate = new Date(`${visitDate}T${startTime}:00.000Z`);
  const endDate = new Date(`${visitDate}T${endTime}:00.000Z`);

  if (Number.isNaN(startDate.getTime()) || Number.isNaN(endDate.getTime())) {
    throw new Error(`Unable to parse visit date/slot: ${visitDate} ${timeSlot}`);
  }

  return {
    slotStartAt: startDate.toISOString(),
    slotEndAt: endDate.toISOString(),
  };
}

/**
 * Consolidates user notes with visitor contact details (`visitorEmail`, `visitorPhone`)
 * so contact metadata is preserved in the backend `ScheduleVisitRequest.notes` field.
 *
 * @param request - Validated visit scheduling request.
 * @returns Consolidated notes string.
 */
export function buildConsolidatedVisitNotes(request: VisitSchedulingRequest): string {
  const contactLine = `Contact: ${request.visitorEmail} | ${request.visitorPhone}`;
  const trimmedNotes = request.notes?.trim();
  return trimmedNotes ? `${trimmedNotes}\n${contactLine}` : contactLine;
}

/**
 * Maps a frontend {@link VisitSchedulingRequest} into the backend `ScheduleVisitRequest` JSON payload.
 *
 * @param request - Validated visit scheduling input.
 * @param tenantId - Optional authenticated user ID from Zustand session.
 * @returns Backend-compatible {@link ScheduleVisitRequestPayload}.
 */
export function mapToScheduleVisitRequest(
  request: VisitSchedulingRequest,
  tenantId?: string | null
): ScheduleVisitRequestPayload {
  const { slotStartAt, slotEndAt } = toVisitSlotInstants(
    request.visitDate,
    request.timeSlot
  );

  return {
    propertyId: request.propertyId,
    ...(tenantId ? { tenantId } : {}),
    visitorName: request.visitorName,
    slotStartAt,
    slotEndAt,
    notes: buildConsolidatedVisitNotes(request),
  };
}

function createIdempotencyKey(): string {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  return `visit-idem-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

function normalizeVisitStatus(rawStatus?: string): VisitSchedulingStatus {
  if (rawStatus === "CONFIRMED") {
    return "CONFIRMED";
  }
  return "PENDING_CONFIRMATION";
}

/**
 * Real HTTP adapter implementing {@link VisitSchedulingRepository} against
 * `POST /api/v1/visits` via the Spring Cloud API Gateway (`GPWP-118` / `FE-17` Phase B).
 */
export class HttpVisitSchedulingRepository implements VisitSchedulingRepository {
  private readonly client: GatewayClient;

  /**
   * Creates an HTTP visit scheduling adapter.
   *
   * @param client - Gateway HTTP client instance (injectable for unit tests).
   */
  constructor(client: GatewayClient = new GatewayClient()) {
    this.client = client;
  }

  /**
   * Sends a visit scheduling request to `POST /api/v1/visits` with idempotency headers
   * and maps HTTP status codes (`201`, `404`, `409`, `410`, `400`, `422`) to domain errors.
   *
   * @param request - Validated visit scheduling payload.
   * @returns Mapped {@link VisitSchedulingResult} from the `201 Created` response.
   * @throws Error with user-friendly message on `409`, `404`/`410`, or `400`/`422` responses.
   */
  async scheduleVisit(request: VisitSchedulingRequest): Promise<VisitSchedulingResult> {
    const authSession = useShellStore.getState().authSession;
    const idempotencyKey = request.idempotencyKey ?? createIdempotencyKey();
    const payload = mapToScheduleVisitRequest(request, authSession.userId);

    const headers: Record<string, string> = {
      "Content-Type": "application/json",
      "Idempotency-Key": idempotencyKey,
    };

    if (authSession.userId) {
      headers["X-User-Id"] = authSession.userId;
    }

    try {
      const response = await this.client.request<ScheduleVisitApiResponse>("/api/v1/visits", {
        method: "POST",
        headers,
        body: JSON.stringify(payload),
      });

      return {
        visitId: response.visitId,
        propertyId: response.propertyId ?? request.propertyId,
        visitDate: request.visitDate,
        timeSlot: request.timeSlot,
        status: normalizeVisitStatus(response.status),
        lockExpiresAt: response.lockExpiresAt,
        createdAt:
          response.createdAt ?? response.audit?.createdAt ?? new Date().toISOString(),
      };
    } catch (error) {
      if (error instanceof GatewayHttpError) {
        if (error.status === 401) {
          throw new Error(
            "Authentication required (401). Sign in from /auth or Keycloak before scheduling a visit."
          );
        }
        if (error.status === 403) {
          throw new Error(
            "Access denied (403). Your current account role does not allow scheduling this visit."
          );
        }
        if (error.status === 409) {
          throw new Error(
            "This time slot is temporarily locked by another user (10-minute Redis lock). Please choose another slot or try again shortly."
          );
        }
        if (error.status === 404 || error.status === 410) {
          throw new Error(
            "The selected property does not exist or is no longer available."
          );
        }
        if (error.status === 400 || error.status === 422) {
          throw new Error(error.message || "Invalid visit scheduling request.");
        }
      }
      throw error;
    }
  }
}
