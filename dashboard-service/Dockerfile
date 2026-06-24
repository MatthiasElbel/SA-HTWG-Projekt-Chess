FROM python:3.10-slim

WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
COPY dashboard-service/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

# dashboard main.py imports agents.dashboard — copy from project root context
COPY dashboard-service/main.py .
COPY agents/dashboard.py agents/

EXPOSE 8093
HEALTHCHECK --interval=15s --timeout=5s --start-period=10s --retries=3 \
  CMD curl -f http://localhost:8093/health || exit 1
CMD ["python3", "main.py"]
