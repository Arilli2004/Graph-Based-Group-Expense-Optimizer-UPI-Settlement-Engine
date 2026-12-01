FROM python:3.11-slim
WORKDIR /app

RUN apt-get update && apt-get install -y --no-install-recommends \
    curl libgomp1 libglib2.0-0 libgl1 tesseract-ocr && \
    rm -rf /var/lib/apt/lists/*

COPY requirements.txt requirements-ocr.txt ./
RUN pip install --no-cache-dir -r requirements-ocr.txt

COPY app ./app

RUN addgroup --system --gid 1001 aiuser && \
    adduser --system --home /home/aiuser --uid 1001 --ingroup aiuser aiuser && \
    mkdir -p /home/aiuser/.paddleocr && \
    chown -R aiuser:aiuser /home/aiuser
ENV HOME=/home/aiuser
USER aiuser

EXPOSE 8000
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
