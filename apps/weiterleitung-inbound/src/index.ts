export interface Env {
	INGEST_URL: string;
	INGEST_TOKEN: string;
	FALLBACK_ADDRESS: string;
	REVERSE_ALIAS_PREFIX?: string;
	CF_ACCESS_CLIENT_ID?: string;
	CF_ACCESS_CLIENT_SECRET?: string;
}

const INGEST_TIMEOUT_MS = 20_000;

/**
 * Hands each message to weiterleitung's `POST /ingest`. When the box can't be
 * reached, mail to an alias is forwarded unrewritten to FALLBACK_ADDRESS so
 * nothing is lost; mail to a reverse alias (your own replies) is bounced so you
 * can resend it later, since forwarding it would only loop back to you.
 */
export default {
	async email(message: ForwardableEmailMessage, env: Env): Promise<void> {
		// Buffered so a failed upload can't leave the stream half-consumed.
		const raw = await new Response(message.raw).arrayBuffer();

		const outcome = await ingest(message, raw, env);
		if (outcome.kind === "accepted") {
			return;
		}
		if (outcome.kind === "rejected") {
			message.setReject(outcome.reason);
			return;
		}

		console.warn(`weiterleitung unreachable for ${message.to}: ${outcome.detail}`);
		if (isReverseAlias(message.to, env.REVERSE_ALIAS_PREFIX ?? "ct")) {
			message.setReject("Alias service temporarily unavailable; please resend later");
			return;
		}
		await message.forward(
			env.FALLBACK_ADDRESS,
			new Headers({ "X-Weiterleitung-Fallback": "unreachable" })
		);
	},
};

type Outcome =
	| { kind: "accepted" }
	| { kind: "rejected"; reason: string }
	| { kind: "unavailable"; detail: string };

async function ingest(
	message: ForwardableEmailMessage,
	raw: ArrayBuffer,
	env: Env
): Promise<Outcome> {
	const headers = new Headers({
		Authorization: `Bearer ${env.INGEST_TOKEN}`,
		"Content-Type": "message/rfc822",
		"X-Envelope-From": message.from,
		"X-Envelope-To": message.to,
	});
	if (env.CF_ACCESS_CLIENT_ID && env.CF_ACCESS_CLIENT_SECRET) {
		headers.set("CF-Access-Client-Id", env.CF_ACCESS_CLIENT_ID);
		headers.set("CF-Access-Client-Secret", env.CF_ACCESS_CLIENT_SECRET);
	}

	let response: Response;
	try {
		response = await fetch(env.INGEST_URL, {
			method: "POST",
			headers,
			body: raw,
			signal: AbortSignal.timeout(INGEST_TIMEOUT_MS),
		});
	} catch (error) {
		return { kind: "unavailable", detail: String(error) };
	}

	if (response.ok) {
		return { kind: "accepted" };
	}
	// weiterleitung's permanent verdicts: unknown/disabled alias, foreign
	// sender on a reverse alias, or a message over the size limit.
	if (response.status === 422 || response.status === 413) {
		return { kind: "rejected", reason: await rejectReason(response) };
	}
	return { kind: "unavailable", detail: `HTTP ${response.status}` };
}

async function rejectReason(response: Response): Promise<string> {
	if (response.status === 413) {
		return "Message too large";
	}
	try {
		const body = (await response.json()) as { reason?: unknown };
		if (typeof body.reason === "string" && body.reason) {
			return body.reason;
		}
	} catch {
		// Fall through to the generic reason.
	}
	return "Recipient rejected";
}

function isReverseAlias(address: string, prefix: string): boolean {
	return address.toLowerCase().startsWith(`${prefix.toLowerCase()}.`);
}
