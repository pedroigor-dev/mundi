# Decisões técnicas

## Java 21 + Spring Boot

O backend tem uma responsabilidade concreta: descobrir páginas relevantes em índices educacionais, coletar HTML e extrair questões com procedência. Java foi escolhido para aprofundar a experiência do autor com Spring e para usar bibliotecas maduras de parsing HTML e robots.txt. NestJS também atenderia ao problema; a linguagem não determina a qualidade da solução.

## Monólito modular

Uma aplicação Spring com módulos por responsabilidade: `source`, `crawl`, `extraction`, `search`. Não há demanda de equipes independentes, volume medido ou necessidade de escalonar módulos separadamente que justifique microsserviços. Frontend e backend compartilham um repositório e são processos separados.

## Busca por índices

O catálogo define os índices e os domínios aceitos. A matéria escolhe as fontes; o assunto filtra links relevantes no índice. Atualmente há cinco índices do Toda Matéria. Não existe motor de busca global, travessia recursiva ilimitada nem uso de Google sem API. Páginas fora dos índices não serão descobertas.

## Extração configurável

Cada fonte define seletores CSS, limites de seção e versão do extrator. Ajustar regras exige inspeção do HTML e um teste com fixture autoral que reproduza sua estrutura. O conteúdo não é usado para treinar modelos. Uma versão acompanha cada resultado para ajudar a investigar mudanças no HTML da origem.

## Resiliência e acesso

- Uma busca ativa por instância; excedentes recebem HTTP 429.
- Coleta sequencial, intervalo mínimo de um segundo e respeito ao Crawl-delay até cinco segundos. Valores maiores interrompem aquela fonte.
- Timeout de seis segundos por acesso, corpo limitado a 1 MB, até duas fontes por matéria e três páginas de exercícios por índice.
- robots.txt precisa ser consultado com sucesso. Falhas e redirecionamentos interrompem a coleta. Não há contorno de bloqueios ou autenticação.
- HTTPS, host exato, sem credenciais na URL, portas alternativas ou redirecionamentos. Endereços privados conhecidos são recusados por DNS.
- Cache em memória limitado a 50 páginas por dez minutos e 50 regras robots por uma hora. Não persiste ao reiniciar.
- Falha de uma página produz aviso; resultados de outras páginas continuam disponíveis.

A checagem DNS é uma defesa adicional, não substitui controle de saída de rede em produção. A resolução feita pelo cliente HTTP pode ocorrer após a validação; uma publicação deve incluir egress control, autenticação, limite por usuário e observabilidade operacional. A API está vinculada a 127.0.0.1 por padrão.

## Fronteira frontend/backend

O navegador envia matéria e assunto ao Next, que encaminha para o Spring usando `MUNDI_API_URL`. O navegador não recebe acesso a URLs arbitrárias de coleta. O Next trata a indisponibilidade da API; o React mostra carregamento, cancela a resposta local ao voltar ao início e exibe fontes, avisos e estado vazio. Cancelar no navegador não interrompe uma coleta já iniciada no servidor.

## Conteúdo e revisão

A extração usa texto, não injeta HTML remoto no frontend. Gabaritos e anúncios conhecidos são removidos, mas mudanças de layout podem exigir manutenção. Imagens e fórmulas visuais são sinalizadas para consulta na fonte. A versão inicial não produz uma reprodução completa de questões com elementos visuais. O professor deve revisar a lista antes de imprimir.

robots.txt orienta acesso automatizado, não concede licença sobre conteúdo. As fontes são preservadas na tela e impressão; direitos de uso e termos devem ser avaliados antes de distribuição comercial. A fonte inicial sinaliza `search=yes`, `ai-input=no` e `ai-train=no`.

## Testes e CI

Os testes JUnit verificam regras de extração, separação de respostas, deduplicação, seleção de links, falhas parciais, robots.txt, bloqueio de destinos e validação HTTP. Usam fixtures autorais e mocks, sem depender da internet. O modelo de GitHub Actions em `docs/ci` executará testes e build quando ativado; a pipeline executa verificações, ela não substitui os testes. A busca real foi conferida separadamente, incluindo a interface e remoção de uma questão.
