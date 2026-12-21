import {OverlayMessages} from "~/overlay/OverlayProtocol";
import * as z from "~/utils/Zod";

const MAX_URL_LENGTH = 32_768

const DownloadTargetSchema = z.discriminatedUnion("kind", [
    z.object({kind: z.literal("direct"), url: z.string().max(MAX_URL_LENGTH)}),
    z.object({kind: z.literal("media"), id: z.string().max(64)}),
])

const OverlayRequestSchema = z.discriminatedUnion("type", [
    z.object({type: z.literal(OverlayMessages.GET_STATE), documentStartedAt: z.number()}),
    z.object({type: z.literal(OverlayMessages.DOWNLOAD), target: DownloadTargetSchema}),
])

/** Null for the messages of the rest of the extension, and for malformed ones. */
export function parseOverlayRequest(message: unknown): z.infer<typeof OverlayRequestSchema> | null {
    return OverlayRequestSchema.safeParse(message).data ?? null
}
