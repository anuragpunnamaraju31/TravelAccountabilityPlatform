# syntax=docker/dockerfile:1
# Build context is the REPOSITORY ROOT (the service reads ./data, which lives outside ai-service/):
#   docker build -f ai-service/Dockerfile .
# python:3.12 is used because faiss-cpu publishes wheels for it; on newer Pythons the service
# falls back to its NumPy cosine index automatically.
FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
RUN useradd --system --uid 10001 --no-create-home appuser
WORKDIR /srv
COPY ai-service/requirements.txt ./requirements.txt
RUN pip install --no-cache-dir -r requirements.txt
COPY ai-service/app ./ai-service/app
COPY data ./data
WORKDIR /srv/ai-service
ENV DATA_DIR=/srv/data
USER appuser
EXPOSE 8001
# LLM_API_KEY / LLM_MODEL / AI_SERVICE_INTERNAL_TOKEN come from the environment; without an LLM key it runs fully locally.
CMD ["python", "-m", "uvicorn", "app.main:create_app", "--factory", "--host", "0.0.0.0", "--port", "8001"]
