import assert from "node:assert/strict";
import { afterEach, mock, test } from "node:test";
import worker from "./index.ts";

const env = {
	INGEST_URL: "https://mail.example.com/ingest",
	INGEST_TOKEN: "secret",
	FALLBACK_ADDRESS: "me@personal.example",
	REVERSE_ALIAS_PREFIX: "ct",
};

afterEach(() => mock.restoreAll());

function emailMessage(to, from = "support@shop.example") {
	const calls = { rejected: null, forwarded: null };
	const message = {
		from,
		to,
		raw: new Response("Subject: Hi\r\n\r\nHello\r\n").body,
		setReject(reason) {
			calls.rejected = reason;
		},
		async forward(rcptTo, headers) {
			calls.forwarded = { rcptTo, headers };
		},
	};
	return { message, calls };
}

function ingestResponds(response) {
	return mock.method(globalThis, "fetch", async () =>
		typeof response === "function" ? response() : response
	);
}

test("accepted mail is neither rejected nor forwarded", async () => {
	const fetch = ingestResponds(new Response('{"status":"accepted"}', { status: 202 }));
	const { message, calls } = emailMessage("shop.1a2b@alias.example");

	await worker.email(message, env);

	const [url, init] = fetch.mock.calls[0].arguments;
	assert.equal(url, env.INGEST_URL);
	assert.equal(init.headers.get("Authorization"), "Bearer secret");
	assert.equal(init.headers.get("X-Envelope-From"), "support@shop.example");
	assert.equal(init.headers.get("X-Envelope-To"), "shop.1a2b@alias.example");
	assert.match(new TextDecoder().decode(init.body), /Hello/);
	assert.equal(calls.rejected, null);
	assert.equal(calls.forwarded, null);
});

test("a rejection from weiterleitung is passed back to the sender", async () => {
	ingestResponds(
		Response.json({ error: "rejected", reason: "No such alias: x@alias.example" }, { status: 422 })
	);
	const { message, calls } = emailMessage("x@alias.example");

	await worker.email(message, env);

	assert.equal(calls.rejected, "No such alias: x@alias.example");
	assert.equal(calls.forwarded, null);
});

test("oversized messages are rejected", async () => {
	ingestResponds(new Response("", { status: 413 }));
	const { message, calls } = emailMessage("shop.1a2b@alias.example");

	await worker.email(message, env);

	assert.equal(calls.rejected, "Message too large");
});

for (const [name, response] of [
	["a network error", () => Promise.reject(new TypeError("fetch failed"))],
	["a tunnel error", new Response("", { status: 530 })],
	["a temporary failure", new Response("", { status: 503 })],
]) {
	test(`alias mail falls back to the real inbox on ${name}`, async () => {
		ingestResponds(response);
		const { message, calls } = emailMessage("shop.1a2b@alias.example");
		mock.method(console, "warn", () => {});

		await worker.email(message, env);

		assert.equal(calls.rejected, null);
		assert.equal(calls.forwarded.rcptTo, "me@personal.example");
		assert.equal(calls.forwarded.headers.get("X-Weiterleitung-Fallback"), "unreachable");
	});
}

test("replies through a reverse alias are bounced, not looped back, while down", async () => {
	ingestResponds(new Response("", { status: 502 }));
	const { message, calls } = emailMessage("ct.9f2a1b@alias.example", "me@personal.example");
	mock.method(console, "warn", () => {});

	await worker.email(message, env);

	assert.match(calls.rejected, /temporarily unavailable/);
	assert.equal(calls.forwarded, null);
});

test("Access service-token headers are sent when configured", async () => {
	const fetch = ingestResponds(new Response("", { status: 202 }));
	const { message } = emailMessage("shop.1a2b@alias.example");

	await worker.email(message, {
		...env,
		CF_ACCESS_CLIENT_ID: "id.access",
		CF_ACCESS_CLIENT_SECRET: "shh",
	});

	const [, init] = fetch.mock.calls[0].arguments;
	assert.equal(init.headers.get("CF-Access-Client-Id"), "id.access");
	assert.equal(init.headers.get("CF-Access-Client-Secret"), "shh");
});
