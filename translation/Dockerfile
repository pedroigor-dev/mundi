FROM python:3.12-slim-bookworm
RUN apt-get update && apt-get install -y --no-install-recommends libgomp1 \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --uid 10001 --create-home mundi
WORKDIR /app
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt
COPY setup.py server.py ./
RUN python setup.py && chown -R mundi:mundi /app
ENV TRANSLATOR_HOST=0.0.0.0 PYTHONUNBUFFERED=1 OMP_NUM_THREADS=2
USER mundi
EXPOSE 8090
CMD ["python", "server.py"]
