FROM searxng/searxng@sha256:649ac027b32c7175cd21f7dfb52d2aac208a4366d8fdb5df9861320b8c377581
COPY settings.render.yml /etc/searxng/settings.yml
COPY service_auth.py /usr/local/searxng/service_auth.py
# Preserve the upstream initialization; replace only the WSGI entry point.
RUN sed -i 's/granian searx.webapp:app/granian --factory service_auth:create_app/' /usr/local/searxng/entrypoint.sh
ENV GRANIAN_WORKERS=1 GRANIAN_BLOCKING_THREADS=2 SEARXNG_PORT=10000
