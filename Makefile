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
	python3 agents/feature_agent.py "$(PROMPT)"

test:
	python3 agents/test_agent.py $(if $(ISSUE),--issue $(ISSUE),)

code:
	python3 agents/code_agent.py $(if $(ISSUE),--issue $(ISSUE),)

dashboard:
	sbt coverage test coverageReport
	python3 agents/dashboard.py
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
	python3 agents/feature_agent.py "$(PROMPT)"
	@echo ""
	@echo "Issues erstellt. Gib die Issue-Nummer ein und drücke Enter:"
	@read ISSUE; \
	echo "═══════════════════════════════════════"; \
	echo "  Step 2/3 — TestAgent (Issue #$$ISSUE)"; \
	echo "═══════════════════════════════════════"; \
	python3 agents/test_agent.py --issue $$ISSUE; \
	echo ""; \
	echo "═══════════════════════════════════════"; \
	echo "  Step 3/3 — CodeAgent (Issue #$$ISSUE)"; \
	echo "═══════════════════════════════════════"; \
	python3 agents/code_agent.py --issue $$ISSUE
	$(MAKE) dashboard

# ── Bot Service ───────────────────────────────────────────────────────────

bot-setup:
	pip install -r bot-service/requirements.txt

bot-start:
	@echo "Starte Bot-Service auf Port 8090..."
	nohup python3.10 bot-service/main.py > /tmp/bot-service.log 2>&1 &

puzzle-setup:
	pip install -r puzzle-service/requirements.txt

puzzle-start:
	@echo "Starte Puzzle-Service auf Port 8091..."
	nohup python3.10 puzzle-service/main.py > /tmp/puzzle-service.log 2>&1 &

openings-setup:
	pip install -r openings-service/requirements.txt

openings-start:
	@echo "Starte Openings-Service auf Port 8092..."
	nohup python3.10 openings-service/main.py > /tmp/openings-service.log 2>&1 &

services-setup: bot-setup puzzle-setup openings-setup

services-start: bot-start puzzle-start openings-start
	@echo "Alle drei Services gestartet (8090 / 8091 / 8092)"

# ── Setup ─────────────────────────────────────────────────────────────────

setup:
	pip install -r agents/requirements.txt
	@echo "ANTHROPIC_API_KEY in .env setzen oder exportieren"
