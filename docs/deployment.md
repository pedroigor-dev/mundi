# Deploy do beta

O Mundi precisa de quatro processos: Next.js, Java, SearXNG e o tradutor Python.
Publicar somente a interface deixa busca, tradução e PDF indisponíveis. O pacote Docker
inclui os quatro, mais um Nginx que limita as solicitações. Não exige chave de busca paga.

## Executar o pacote de produção

Na raiz do repositório, com Docker Compose v2 instalado:

1. Copie `deploy/.env.example` para `deploy/.env`.
2. Preencha `SEARXNG_SECRET` com 32 bytes aleatórios em hexadecimal. Exemplo:
   `python -c "import secrets; print(secrets.token_hex(32))"`.
3. Construa os serviços **em sequência**, para reduzir o pico de memória:

```sh
docker compose --env-file deploy/.env -f deploy/compose.yaml build web
docker compose --env-file deploy/.env -f deploy/compose.yaml build api
docker compose --env-file deploy/.env -f deploy/compose.yaml build translator
docker compose --env-file deploy/.env -f deploy/compose.yaml up -d --wait
```

Abra `http://localhost:3100`. É uma execução de produção local, ainda não uma publicação
na internet. Nenhuma porta de Java, SearXNG ou tradução é publicada no host.
O frontend recebe o endereço do Java em tempo de execução, não no JavaScript do navegador.
O tradutor baixa os modelos uma vez no build, confere os hashes e carrega ambos ao iniciar.
O HTTP do SearXNG interno é autorizado pelo endereço exato em
`MUNDI_SEARXNG_TRUSTED_HTTP_ORIGIN`. Fora de loopback, os demais endereços continuam
exigindo HTTPS; essa configuração não é recebida do formulário de busca.

O conjunto tem limites de memória de aproximadamente 3,2 GiB. Reserve pelo menos 4 GiB
para execução e mais espaço/memória para builds. Os limites não são uma medição de consumo
constante nem uma garantia de capacidade sob carga. Compile uma imagem por vez.

## Publicação sem custo

Restrição definida: **sem custo e sem cartão**. Oracle Always Free foi descartada
porque o cadastro exige cartão para verificação. O próximo provedor a avaliar é Render,
que anuncia Docker gratuito sem cartão. Não há conta vinculada nem deploy público
confirmado por este guia.

O Compose é a referência testada, não um blueprint pronto para Render. Antes de publicar
serviços separados, é necessário configurar os endereços reais, controlar o acesso entre
eles, reaplicar os limites de uso na entrada pública e testar sob a memória/CPU da faixa
gratuita. As imagens do Java e do tradutor foram verificadas com limite de 1 GiB cada;
isso não prova que a mesma configuração cabe em 512 MiB.

- [Docker no Render sem cartão](https://render.com/hosting/docker)

Hugging Face não é tratado como gratuito garantido: sua documentação atual exige plano
pago para criar Spaces Docker/Gradio, mesmo com CPU Basic sem cobrança por hora.
Render oferece serviços gratuitos, mas informa suspensão após 15 minutos sem uso e
750 horas mensais compartilhadas por workspace. Esses limites tornam quatro serviços
gratuitos independentes uma escolha que precisa de avaliação, não um deploy equivalente.
O primeiro acesso após suspensão pode falhar enquanto as dependências acordam; isso
precisa ser tratado e conferido antes de divulgar o beta.

- [Hugging Face Spaces](https://huggingface.co/docs/hub/en/spaces-overview)
- [Limites gratuitos do Render](https://render.com/docs/free)

## Antes de abrir à internet

- Criar a conta e conferir que todos os serviços estão explicitamente na faixa gratuita.
- Repetir build e verificações na arquitetura do servidor escolhido.
- Terminar HTTPS em um proxy no servidor ou na plataforma, encaminhando para
  `127.0.0.1:3100`. O Compose deliberadamente não abre HTTP público.
- Liberar somente HTTPS/HTTP para certificados e SSH restrito ao administrador.
  Não publicar 3000, 8080, 8088 ou 8090.
- Se houver outro proxy antes do Nginx, configurar IP real **apenas para o endereço
  desse proxy confiável**. Sem isso o limite pode ser compartilhado entre visitantes;
  nunca confiar indiscriminadamente em `X-Forwarded-For` enviado pelo cliente.
- Fazer busca, tradução e download no endereço HTTPS final. Um healthcheck verde não
  prova que DuckDuckGo aceita o IP da hospedagem nem que todas as fontes estão acessíveis.

## Operação e limites do beta

- **Uma instância de Java**: o registro de questões fica na memória por até 30 minutos
  e tem orçamento de 32 MB. Reiniciar o Java invalida as listas abertas; a interface
  pede uma nova busca. Não ativar múltiplas réplicas sem compartilhar esse registro.
- Há uma busca, uma importação e uma exportação simultâneas por instância; o tradutor
  também processa uma solicitação por vez. Pedidos excedentes recebem erro para tentar
  novamente, não são colocados numa fila ilimitada.
- O Nginx limita `/api/` a 10 solicitações/minuto por IP, com rajada de 5, até 3 conexões
  simultâneas por IP e corpo de 32 KiB. O Next aplica limites menores por operação
  durante a leitura do corpo, inclusive sem `Content-Length`.
- Logs de containers são rotacionados em três arquivos de até 10 MB por serviço.
- Healthchecks verificam os processos; o tradutor só fica saudável após carregar os
  modelos. Monitorar também buscas reais e os avisos de provedores indisponíveis.
- O botão de relato abre um rascunho de issue no GitHub. O usuário revisa e envia;
  não há envio automático de dados pessoais ou de tokens presentes nas URLs das fontes.
- Páginas bloqueadas, layouts desconhecidos e propostas de redação em PDF podem
  continuar como links. Isso é limitação declarada, não motivo para inventar questões.

## Verificação após deploy

```sh
curl -f http://localhost:3100/api/health
node --experimental-strip-types --test scripts/backend-proxy.test.mjs
MUNDI_TEST_URL=http://localhost:3100 python scripts/verify-search-provider.py --suite beta
```

No PowerShell, use `$env:MUNDI_TEST_URL='http://localhost:3100'` antes do comando Python.
O script precisa de `pypdf`; grava as consultas reais e PDFs em
`output/pdf/beta-verification/`. Resultados dependem das fontes, e zero questões faz
o teste falhar. Inspecione os PDFs renderizados e repita uma tradução no navegador.

```sh
docker compose --env-file deploy/.env -f deploy/compose.yaml ps
docker compose --env-file deploy/.env -f deploy/compose.yaml logs --tail 80
docker compose --env-file deploy/.env -f deploy/compose.yaml down
```

Não há banco de dados de usuários neste beta. O único volume é o cache do buscador.
Para atualizar, guarde o hash publicado, reconstrua e execute `up -d --wait`.
Para rollback, use um checkout separado do hash anterior, reconstrua e suba o mesmo
projeto Compose. Listas abertas expiram quando o Java reinicia.
