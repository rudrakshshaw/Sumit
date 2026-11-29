const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_A = "owner_sumit_a";
const OWNER_B = "owner_other_b";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: denied across all business collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("customers").get());
  await assertFails(unauth.collection("products").get());
  await assertFails(unauth.collection("invoices").get());
  await assertFails(unauth.collection("payments").get());
  await assertFails(unauth.collection("customer_ledgers").get());
  await assertFails(
    unauth.collection("customers").doc("cust_1").set({
      userId: OWNER_A,
      customerCode: "CUST-001",
      name: "Ramesh",
      shopName: "ABC Grocery",
      mobile: "9876543210",
      address: "Main Market",
      openingBalance: 5000,
      creditLimit: 50000,
      totalPurchases: 0,
      totalPayments: 0,
      totalCredits: 0,
      outstandingBalance: 5000,
      lastPaymentDateMillis: 0,
      archived: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("AdminUser and BusinessSettings: owner CRUD and cross-user isolation", async () => {
  const ownerA = testEnv.authenticatedContext(OWNER_A).firestore();
  const ownerB = testEnv.authenticatedContext(OWNER_B).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    ownerA.collection("admin_users").doc(OWNER_A).set({
      userId: OWNER_A,
      email: "sumit@example.com",
      displayName: "Sumit",
      role: "OWNER",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cannot escalate or spoof another uid
  await assertFails(
    ownerB.collection("admin_users").doc(OWNER_A).get()
  );
  await assertFails(
    ownerB.collection("admin_users").doc(OWNER_B).set({
      userId: OWNER_B,
      email: "other@example.com",
      displayName: "Other",
      role: "SUPERADMIN",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    ownerA.collection("settings").doc(OWNER_A).set({
      userId: OWNER_A,
      businessName: "SUMIT STORES",
      tagline: "WHOLESALE GROCERY SUPPLIER",
      phone: "+91 98765 43210",
      address: "APMC Market Yard",
      upiId: "sumitstores@upi",
      accountHolderName: "Sumit Stores",
      includeQrOnInvoice: true,
      stockDeductionPolicy: "ON_SAVE",
      invoicePrefix: "SS",
      nextInvoiceSeq: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    ownerA.collection("settings").doc(OWNER_A).update({
      upiId: "sumit.wholesale@okicici",
      nextInvoiceSeq: 2,
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(ownerB.collection("settings").doc(OWNER_A).get());
  await assertFails(ownerA.collection("settings").doc(OWNER_A).delete());
});

test("Customers, Products, Categories, CustomerPrices: Kotlin payloads, updates, and query alignment", async () => {
  const ownerA = testEnv.authenticatedContext(OWNER_A).firestore();
  const ownerB = testEnv.authenticatedContext(OWNER_B).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    ownerA.collection("categories").doc("cat_1").set({
      userId: OWNER_A,
      name: "Cooking Oil",
      sortOrder: 4,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    ownerA.collection("customers").doc("cust_1").set({
      userId: OWNER_A,
      customerCode: "CUST-001",
      name: "Anil Kumar",
      shopName: "ABC Grocery Store",
      mobile: "9876543210",
      address: "Station Road",
      openingBalance: 5000,
      creditLimit: 50000,
      totalPurchases: 0,
      totalPayments: 0,
      totalCredits: 0,
      outstandingBalance: 5000,
      lastPaymentDateMillis: 0,
      notes: "Regular buyer",
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject extra @DocumentId 'id' field
  await assertFails(
    ownerA.collection("customers").doc("cust_bad").set({
      id: "cust_bad",
      userId: OWNER_A,
      customerCode: "CUST-002",
      name: "Bad",
      shopName: "Bad Shop",
      mobile: "9999999999",
      address: "Addr",
      openingBalance: 0,
      creditLimit: 10000,
      totalPurchases: 0,
      totalPayments: 0,
      totalCredits: 0,
      outstandingBalance: 0,
      lastPaymentDateMillis: 0,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Product create + stock update
  await assertSucceeds(
    ownerA.collection("products").doc("prod_oil").set({
      userId: OWNER_A,
      name: "Fortune Sunflower Oil (1 Litre)",
      brand: "Fortune",
      category: "Cooking Oil",
      unit: "Litre",
      purchaseCost: 122,
      defaultSellingPrice: 140,
      currentStock: 100,
      minStockAlert: 15,
      minOrderQuantity: 5,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    ownerA.collection("products").doc("prod_oil").update({
      currentStock: 85,
      updatedAt: pastDate(1000),
    })
  );

  // Customer-specific pricing
  await assertSucceeds(
    ownerA.collection("customer_prices").doc("cust_1_prod_oil").set({
      userId: OWNER_A,
      customerId: "cust_1",
      productId: "prod_oil",
      customPrice: 137,
      discountPercent: 0,
      bulkMinQty: 20,
      bulkPrice: 134,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered queries succeed; unfiltered fail
  await assertSucceeds(ownerA.collection("customers").where("userId", "==", OWNER_A).get());
  await assertFails(ownerA.collection("customers").get());
  await assertSucceeds(ownerA.collection("products").where("userId", "==", OWNER_A).get());
  await assertFails(ownerA.collection("products").get());

  // Cross-user isolation
  await assertFails(ownerB.collection("customers").doc("cust_1").get());
  await assertFails(ownerB.collection("products").doc("prod_oil").update({ currentStock: 0, updatedAt: pastDate() }));
});

test("Invoices, Payments, CustomerLedgers, InventoryTransactions, AuditLogs: financial integrity and immutability", async () => {
  const ownerA = testEnv.authenticatedContext(OWNER_A).firestore();
  const ownerB = testEnv.authenticatedContext(OWNER_B).firestore();
  const ts = pastDate(10000);
  const nowMs = Date.now() - 10000;

  // Create invoice
  await assertSucceeds(
    ownerA.collection("invoices").doc("inv_1").set({
      userId: OWNER_A,
      invoiceNumber: "SS-0001",
      invoiceDateMillis: nowMs,
      customerId: "cust_1",
      customerName: "Anil Kumar",
      shopName: "ABC Grocery Store",
      customerMobile: "9876543210",
      customerAddress: "Station Road",
      items: [
        {
          productId: "prod_oil",
          productName: "Fortune Sunflower Oil (1 Litre)",
          brand: "Fortune",
          unit: "Litre",
          quantity: 10,
          unitPrice: 137,
          purchaseCost: 122,
          lineTotal: 1370,
          priceSource: "CUSTOM",
        },
      ],
      subtotal: 1370,
      discountAmount: 0,
      deliveryCharges: 50,
      otherCharges: 0,
      grandTotal: 1420,
      totalCost: 1220,
      previousOutstanding: 5000,
      amountPaid: 500,
      balanceDue: 920,
      closingOutstanding: 5920,
      paymentStatus: "PARTIALLY_PAID",
      fulfilmentType: "DELIVERY",
      fulfilmentStatus: "PENDING",
      deliveryAddress: "Station Road",
      fulfilmentDateMillis: nowMs,
      stockDeducted: true,
      version: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Payment update on invoice succeeds
  await assertSucceeds(
    ownerA.collection("invoices").doc("inv_1").update({
      amountPaid: 1420,
      balanceDue: 0,
      closingOutstanding: 5000,
      paymentStatus: "PAID",
      updatedAt: pastDate(2000),
    })
  );

  // Append-only records: payment, ledger, inventory tx, audit log
  await assertSucceeds(
    ownerA.collection("payments").doc("pay_1").set({
      userId: OWNER_A,
      customerId: "cust_1",
      customerName: "Anil Kumar",
      invoiceId: "inv_1",
      invoiceNumber: "SS-0001",
      amount: 500,
      paymentMethod: "UPI",
      transactionId: "UPI12345",
      paymentDateMillis: nowMs,
      idempotencyKey: "key_1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    ownerA.collection("customer_ledgers").doc("led_1").set({
      userId: OWNER_A,
      customerId: "cust_1",
      customerName: "Anil Kumar",
      entryType: "INVOICE",
      referenceId: "inv_1",
      referenceNumber: "SS-0001",
      debitAmount: 1420,
      creditAmount: 0,
      balanceAfter: 6420,
      entryDateMillis: nowMs,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    ownerA.collection("inventory_transactions").doc("tx_1").set({
      userId: OWNER_A,
      productId: "prod_oil",
      productName: "Fortune Sunflower Oil (1 Litre)",
      transactionType: "SALE_DEDUCTION",
      quantityDelta: -10,
      stockAfter: 90,
      unitCost: 122,
      referenceId: "inv_1",
      transactionDateMillis: nowMs,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    ownerA.collection("audit_logs").doc("log_1").set({
      userId: OWNER_A,
      entityType: "INVOICE",
      entityId: "inv_1",
      action: "CREATE",
      summary: "Created invoice SS-0001 for ₹1420",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Financial records cannot be silently deleted or mutated
  await assertFails(ownerA.collection("invoices").doc("inv_1").delete());
  await assertFails(ownerA.collection("payments").doc("pay_1").delete());
  await assertFails(ownerA.collection("payments").doc("pay_1").update({ amount: 9999, updatedAt: pastDate() }));
  await assertFails(ownerA.collection("customer_ledgers").doc("led_1").delete());
  await assertFails(ownerA.collection("customer_ledgers").doc("led_1").update({ debitAmount: 0, updatedAt: pastDate() }));
  await assertFails(ownerA.collection("audit_logs").doc("log_1").delete());

  // Cross-user read denied
  await assertFails(ownerB.collection("invoices").doc("inv_1").get());
  await assertFails(ownerB.collection("payments").where("userId", "==", OWNER_A).get());

  // Cancel invoice locks subsequent edits
  await assertSucceeds(
    ownerA.collection("invoices").doc("inv_1").update({
      paymentStatus: "CANCELLED",
      fulfilmentStatus: "CANCELLED",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    ownerA.collection("invoices").doc("inv_1").update({
      amountPaid: 0,
      balanceDue: 1420,
      closingOutstanding: 6420,
      paymentStatus: "UNPAID",
      updatedAt: pastDate(500),
    })
  );
});
