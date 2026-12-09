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

Restrição definida: **sem custo e sem cartão**. O `render.yaml` cria quatro serviços
`plan: free`, sem banco, disco persistente ou autoscaling. A conta Render já foi acessada;
a publicação foi confirmada em 08/12/2026, com os quatro serviços Free e HTTPS.

**Beta público:** https://mundi-pedroigor-web.onrender.com/

O fluxo público gerou 15 questões de Python, 15 de Direito e uma proposta de redação,
com PDFs. Tradução de consulta e questão de Python, PDF em inglês e troca de idioma
na interface foram verificados. Cálculo de várias variáveis **não passou** no ambiente
público: o índice alternativo retornou páginas, mas nenhuma questão extraída. Os logs
registraram CAPTCHA no DuckDuckGo e limitação de requisições no Brave. Foram mantidos
Bing, Brave e DuckDuckGo no buscador da hospedagem para redundância; isso não elimina
bloqueios nem garante cobertura. Não considerar esse beta um serviço estável.

Versões publicadas: interface/tradutor `4480fb1`; API/buscador `a0ce2ff`.
Blueprint: `exs-dccbg3uq1p3s73fj2o1g`. Os endereços abaixo foram conferidos:

- API: `https://mundi-pedroigor-api.onrender.com`
- Busca: `https://mundi-pedroigor-search.onrender.com`
- Tradução: `https://mundi-pedroigor-translator.onrender.com`

As APIs internas exigem chave; abrir suas raízes no navegador pode retornar 401.

No Render: New > Blueprint > repositório `pedroigor-dev/mundi` > branch `main`.
Revise que os quatro serviços estão Free e que o total é zero. Não adicionar cartão nem
aceitar upgrade. A conexão por repositório público não habilita deploy automático; para
atualizar, sincronize o blueprint e faça deploy manual dos serviços alterados.

Os nomes `mundi-pedroigor-{web,api,search,translator}` têm URLs previstas no blueprint.
**Confira os endereços atribuídos pelo Render**. Se houver sufixos de colisão, atualize
`MUNDI_API_URL`, `MUNDI_SEARXNG_URL`, `MUNDI_TRANSLATION_URL` e `MUNDI_HEALTH_URLS`.

Como Free não recebe tráfego privado, as dependências usam HTTPS com uma chave de serviço
compartilhada, gerada pelo Render no grupo `mundi-service-auth`. Nunca colocar essa chave
em `NEXT_PUBLIC_*`, no navegador ou no Git. API, tradução e busca recusam chamadas sem
chave; somente healthchecks são públicos. O buscador aceita apenas `/search` autenticado.

A interface aplica um orçamento global por instância de dez operações por minuto, com
rajada de dez, sem confiar em IP encaminhado pelo visitante. Antes de uma operação,
verifica em paralelo as dependências (até três minutos de inicialização). Não há ping
periódico para impedir a suspensão. O healthcheck `/api/live` da interface é independente.
Java usa heap de 256 MiB; os containers devem ser testados com teto total de 512 MiB.

Render suspende serviços após 15 minutos sem uso e compartilha 750 horas mensais por
workspace, inclusive com outros projetos existentes. Quatro serviços ligados continuamente
não cabem nessa franquia. Ao esgotar horas, ficam suspensos; sem cartão, exceder banda ou
builds também suspende serviços ou novos builds. O beta é uma demonstração sob esses limites,
não uma garantia de disponibilidade. Scraping também depende da aceitação do IP da hospedagem.

- [Limites gratuitos do Render](https://render.com/docs/free)
- [Docker no Render sem cartão](https://render.com/hosting/docker)

## Servidor próprio: antes de abrir o Compose à internet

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
