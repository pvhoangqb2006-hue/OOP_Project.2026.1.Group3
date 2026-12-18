FROM python:3.12-slim
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 OPENBLAS_NUM_THREADS=1 OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
WORKDIR /app
COPY requirements-serve.txt .
RUN pip install --no-cache-dir -r requirements-serve.txt
COPY fashion-recommendation-service.zip /tmp/service.zip
RUN python -m zipfile -e /tmp/service.zip /app && rm /tmp/service.zip
COPY hm-cohort-tuned-release.zip /models/release.zip
USER 10001:10001
EXPOSE 8001
ENTRYPOINT ["python", "-m", "fashion_model.serve"]
CMD ["--release", "/models/release.zip", "--host", "0.0.0.0", "--port", "8001"]
