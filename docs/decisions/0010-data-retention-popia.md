# ADR-0010: Data retention and POPIA requirements

**Status:** Open. Requires legal review before the first production customer.

## Current position
- Personal information held: user names, work email addresses, password hashes, and actor identifiers in audit
  trails. Business documents may contain names of drivers or receiving staff.
- Data minimisation: events and logs carry identifiers, not personal details; credentials are encrypted;
  passwords are hashed.
- Audit events and goods receipts are immutable by design, which must be reconciled with deletion requests.

## To decide
1. Retention periods per record type (financial records are commonly kept for 5+ years for tax purposes;
   confirm with an advisor).
2. Process for data-subject access and correction requests under POPIA, and who acts as Information Officer.
3. Pseudonymisation of departed users in audit history instead of deletion.
4. Operator agreements with customers (MineFlow as operator, customer as responsible party) and with
   sub-processors (hosting, email).
5. Hosting region and any cross-border transfer implications (POPIA section 72).
