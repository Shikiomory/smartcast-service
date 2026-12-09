FROM python:3.13-slim

WORKDIR /app

COPY requirements.txt .

RUN pip install --no-cache-dir -r requirements.txt

COPY transcribe.py .
COPY worker.py .
COPY storage.py .

CMD ["python", "transcribe.py", "--help"]