import { expect, test } from "@playwright/test";
import fs from "node:fs";
import path from "node:path";
import zlib from "node:zlib";

const SCREENSHOT_DIR = path.resolve(process.cwd(), "../docs/screenshots");

/** Build a valid uncompressed grayscale PNG containing simple high-contrast bands (passes Pillow + magic-byte checks). */
function createSampleReceiptPng(): Buffer {
  const width = 200;
  const height = 100;
  const rawRows: number[] = [];
  for (let y = 0; y < height; y++) {
    rawRows.push(0); // filter byte
    for (let x = 0; x < width; x++) {
      const isTextBand = (y > 20 && y < 35 && x > 20 && x < 160) || (y > 55 && y < 70 && x > 20 && x < 120);
      rawRows.push(isTextBand ? 20 : 250);
    }
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8; // bit depth
  ihdr[9] = 0; // grayscale
  ihdr[10] = 0;
  ihdr[11] = 0;
  ihdr[12] = 0;

  const idatData = zlib.deflateSync(Buffer.from(rawRows));

  const crcTable = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) {
      c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    }
    crcTable[n] = c >>> 0;
  }
  const crc32 = (buf: Buffer) => {
    let c = 0xffffffff;
    for (let i = 0; i < buf.length; i++) {
      c = crcTable[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
    }
    return (c ^ 0xffffffff) >>> 0;
  };
  const makeChunk = (type: string, data: Buffer) => {
    const len = Buffer.alloc(4);
    len.writeUInt32BE(data.length, 0);
    const typeBuf = Buffer.from(type, "ascii");
    const crc = Buffer.alloc(4);
    crc.writeUInt32BE(crc32(Buffer.concat([typeBuf, data])), 0);
    return Buffer.concat([len, typeBuf, data, crc]);
  };

  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    makeChunk("IHDR", ihdr),
    makeChunk("IDAT", idatData),
    makeChunk("IEND", Buffer.alloc(0)),
  ]);
}

test.describe.serial("SplitGraph V2 End-to-End Portfolio QA Suite", () => {
  const tag = String(Date.now());
  const ownerEmail = `pw.owner.${tag}@splitgraph.app`;
  const ownerUpi = `pwowner${tag}@okaxis`;
  const payerEmail = `pw.payer.${tag}@splitgraph.app`;
  const payerUpi = `pwpayer${tag}@okicici`;
  const groupName = `Playwright Trip ${tag}`;

  test.beforeAll(() => {
    fs.mkdirSync(SCREENSHOT_DIR, { recursive: true });
  });

  test("1. Registers two isolated users, creates a group, adds members, and splits EQUAL & EXACT expenses", async ({
    page,
  }) => {
    const consoleErrors: string[] = [];
    page.on("console", (m) => {
      if (m.type() === "error") consoleErrors.push(m.text());
    });

    // Register Payer first via /register
    await page.goto("/register");
    await page.getByLabel("Full Name").fill("Playwright Payer");
    await page.getByLabel("Email").fill(payerEmail);
    await page.getByLabel("UPI ID").fill(payerUpi);
    await page.getByLabel("Password (min 8 chars)").fill("Playwright@2026");
    await page.getByRole("button", { name: "Create Account" }).click();
    await expect(page).toHaveURL(/\/app$/);
    await page.getByRole("button", { name: "Sign out" }).click();
    await expect(page).toHaveURL(/\/login$/);

    // Register Owner via /register
    await page.getByRole("link", { name: "Create an account" }).click();
    await expect(page).toHaveURL(/\/register$/);
    await page.getByLabel("Full Name").fill("Playwright Owner");
    await page.getByLabel("Email").fill(ownerEmail);
    await page.getByLabel("UPI ID").fill(ownerUpi);
    await page.getByLabel("Password (min 8 chars)").fill("Playwright@2026");
    await page.getByRole("button", { name: "Create Account" }).click();
    await expect(page).toHaveURL(/\/app$/);

    // Navigate to Groups & Expenses, create group, add 2 more members (Payer + Charlie)
    await page.getByRole("link", { name: "Groups & Expenses" }).click();
    await expect(page).toHaveURL(/\/app\/groups/);

    await page.getByPlaceholder("Group name (e.g. Ladakh Trip 2026)").fill(groupName);
    await page.getByRole("button", { name: "Create Group" }).click();
    await expect(page.getByRole("heading", { name: groupName })).toBeVisible();

    await page.getByPlaceholder("Full name").fill("Playwright Payer");
    await page.getByPlaceholder("UPI ID (e.g. priya@okaxis)").fill(payerUpi);
    await page.getByPlaceholder("Email (optional)").fill(payerEmail);
    await page.getByRole("button", { name: "Add Member" }).click();
    await expect(page.getByText(payerUpi).first()).toBeVisible();

    await page.getByPlaceholder("Full name").fill("Charlie Guest");
    await page.getByPlaceholder("UPI ID (e.g. priya@okaxis)").fill(`pwcharlie${tag}@oksbi`);
    await page.getByRole("button", { name: "Add Member" }).click();
    await expect(page.getByText(`pwcharlie${tag}@oksbi`).first()).toBeVisible();

    // Add EQUAL expense
    await page.getByLabel("Description").fill("Hostel Mess Dinner");
    await page.getByLabel("Amount (₹)").fill("900");
    await page.getByRole("button", { name: "Record Expense" }).click();
    await expect(page.getByText("Hostel Mess Dinner").first()).toBeVisible();

    // Validate Exact mismatch error & auto-split equally
    await page.getByLabel("Description").fill("Cab Ride Share");
    await page.getByLabel("Amount (₹)").fill("600");
    await page.getByRole("button", { name: "Exact Amounts" }).click();
    await page.getByRole("button", { name: "Record Expense" }).click();
    await expect(page.getByRole("alert")).toContainText("Exact split shares must sum exactly");

    await page.getByRole("button", { name: "Auto-split equally" }).click();
    await page.getByRole("button", { name: "Record Expense" }).click();
    await expect(page.getByText("Cab Ride Share").first()).toBeVisible();

    expect(consoleErrors).toEqual([]);
  });

  test("2. Graph optimization, strategy switching, analytics, What-If simulation, AI assistant, receipt OCR & themes", async ({
    page,
  }) => {
    const consoleErrors: string[] = [];
    page.on("console", (m) => {
      if (m.type() === "error") consoleErrors.push(m.text());
    });

    await page.goto("/login");
    await page.getByLabel("Email").fill(ownerEmail);
    await page.getByLabel("Password").fill("Playwright@2026");
    await page.getByRole("button", { name: "Sign In" }).click();
    await expect(page).toHaveURL(/\/app$/);
    await expect(page.getByText("Financial Overview")).toBeVisible();

    // Dashboard dark + light theme screenshots
    await page.waitForTimeout(450);
    await page.screenshot({ path: path.join(SCREENSHOT_DIR, "dashboard-dark.png") });
    await page.getByRole("button", { name: /Switch to light mode/i }).click();
    await expect(page.locator("html")).not.toHaveClass(/dark/);
    await page.waitForTimeout(300);
    await page.screenshot({ path: path.join(SCREENSHOT_DIR, "dashboard-light.png") });
    await page.getByRole("button", { name: /Switch to dark mode/i }).click();

    // Graph optimization & algorithm switching
    await page.getByRole("link", { name: "Graph Intelligence" }).click();
    await expect(page.getByText("Graph Intelligence & Algorithm Comparison")).toBeVisible();
    await page.getByRole("button", { name: /Bitmask DP Partition/i }).click();
    await expect(page.getByText("PROVEN EXACT")).toBeVisible();
    await page.getByRole("button", { name: /Exact Backtracking/i }).click();
    await expect(page.getByText("PROVEN EXACT")).toBeVisible();
    await page.getByRole("button", { name: "Next step" }).click();
    await page.waitForTimeout(400);
    await page.screenshot({ path: path.join(SCREENSHOT_DIR, "graph-optimizer.png") });
    await page.getByRole("button", { name: "Generate & Save Settlement Plan" }).click();
    await expect(page.getByText(/Saved EXACT settlement plan/i)).toBeVisible();

    // Analytics & charts
    await page.getByRole("link", { name: "Analytics" }).click();
    await expect(page.getByText("Financial Analytics & Reports")).toBeVisible();
    await page.waitForTimeout(500);
    await page.screenshot({ path: path.join(SCREENSHOT_DIR, "analytics-charts.png") });

    // What-If Simulation
    await page.getByRole("link", { name: "What-If Simulator" }).click();
    await page.getByRole("button", { name: "Run What-If Simulation" }).click();
    await expect(page.getByText("Simulated Outcome")).toBeVisible();

    // Receipt Upload & manual approval
    await page.getByRole("link", { name: "AI Receipt OCR" }).click();
    const receiptBuf = createSampleReceiptPng();
    await page.getByLabel("Upload receipt image or PDF").setInputFiles({
      name: `receipt-${tag}.png`,
      mimeType: "image/png",
      buffer: receiptBuf,
    });
    await page.getByRole("button", { name: "Scan Receipt via AI OCR" }).click();
    await expect(page.getByText(`receipt-${tag}.png`).first()).toBeVisible();
    await page.screenshot({ path: path.join(SCREENSHOT_DIR, "receipt-ocr.png") });
    await page.getByPlaceholder("Verified total (₹)").first().fill("250.00");
    await page.getByRole("button", { name: "Approve & Record Expense" }).first().click();
    await expect(page.getByText(/Approved and saved as Expense/i).first()).toBeVisible();

    // AI Assistant
    await page.getByRole("link", { name: "AI Assistant" }).click();
    await page.getByLabel("Ask the AI financial assistant").fill("Generate a settlement summary");
    await page.getByRole("button", { name: "Ask" }).click();
    await expect(page.getByText(/total group spend/i).first()).toBeVisible();
    await page.screenshot({ path: path.join(SCREENSHOT_DIR, "ai-assistant.png") });

    // Switch to Debtor (Playwright Payer) -> verify UPI Payment Modal & QR code SVG rendering
    await page.getByRole("button", { name: "Sign out" }).click();
    await expect(page).toHaveURL(/\/login$/);
    await page.getByLabel("Email").fill(payerEmail);
    await page.getByLabel("Password").fill("Playwright@2026");
    await page.getByRole("button", { name: "Sign In" }).click();
    await expect(page).toHaveURL(/\/app$/);

    await page.getByRole("link", { name: "Settlements & UPI" }).click();
    await expect(page.getByRole("button", { name: "Pay / QR" }).first()).toBeVisible();
    await page.getByRole("button", { name: "Pay / QR" }).first().click();
    await expect(page.getByRole("dialog", { name: "Scan & Pay via UPI" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Open UPI App" })).toHaveAttribute("href", /^upi:\/\/pay\?/);
    await page.screenshot({ path: path.join(SCREENSHOT_DIR, "upi-qr-modal.png") });
    await page.keyboard.press("Escape");
    await expect(page.getByRole("dialog")).toHaveCount(0);

    // Mobile responsiveness (390x844)
    await page.setViewportSize({ width: 390, height: 844 });
    await page.goto("/app");
    await expect(page.getByText("Financial Overview")).toBeVisible();
    const hasOverflow = await page.evaluate(
      () => document.documentElement.scrollWidth > window.innerWidth
    );
    expect(hasOverflow).toBe(false);
    await page.screenshot({ path: path.join(SCREENSHOT_DIR, "mobile-responsive.png") });

    expect(consoleErrors).toEqual([]);
  });
});
