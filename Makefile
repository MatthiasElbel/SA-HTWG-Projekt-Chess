# Chess Agent Pipeline
# Usage:
#   make feature PROMPT="PGN Export hinzufügen"
#   make test    ISSUE=5
#   make code    ISSUE=5
#   make dashboard
#   make pipeline PROMPT="Threefold repetition"   # alles in einem

.PHONY: feature test code dashboard pipeline setup

# ── Einzelne Schritte ─────────────────────────────────────────────────────

feature:
	python agents/feature_agent.py "$(PROMPT)"

test:
	python agents/test_agent.py $(if $(ISSUE),--issue $(ISSUE),)

code:
	python agents/code_agent.py $(if $(ISSUE),--issue $(ISSUE),)

dashboard:
	sbt coverage test coverageReport
	python agents/dashboard.py
	@echo ""
	@echo "Dashboard: target/dashboard/index.html"
	xdg-open target/dashboard/index.html 2>/dev/null || open target/dashboard/index.html 2>/dev/null || true

# ── Alles in einem ────────────────────────────────────────────────────────
# Fragt nach dem Feature-Prompt, führt alle 3 Agents durch

pipeline:
ifndef PROMPT
	$(error Bitte PROMPT angeben: make pipeline PROMPT="mein Feature")
endif
	@echo "═══════════════════════════════════════"
	@echo "  Step 1/3 — FeatureAgent"
	@echo "═══════════════════════════════════════"
	python agents/feature_agent.py "$(PROMPT)"
	@echo ""
	@echo "Issues erstellt. Gib die Issue-Nummer ein und drücke Enter:"
	@read ISSUE; \
	echo "═══════════════════════════════════════"; \
	echo "  Step 2/3 — TestAgent (Issue #$$ISSUE)"; \
	echo "═══════════════════════════════════════"; \
	python agents/test_agent.py --issue $$ISSUE; \
	echo ""; \
	echo "═══════════════════════════════════════"; \
	echo "  Step 3/3 — CodeAgent (Issue #$$ISSUE)"; \
	echo "═══════════════════════════════════════"; \
	python agents/code_agent.py --issue $$ISSUE
	$(MAKE) dashboard

# ── Setup ─────────────────────────────────────────────────────────────────

setup:
	pip install -r agents/requirements.txt
	@echo "ANTHROPIC_API_KEY in .env setzen oder exportieren"
