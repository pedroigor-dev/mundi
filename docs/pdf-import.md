# Importar questões de provas em PDF

No card inicial, abra **Importar questões de uma prova em PDF**, cole o link HTTPS direto
e clique em **Importar questões**. A matéria é um rótulo; o assunto é um filtro opcional
por palavras do enunciado. Deixe o assunto vazio para percorrer a prova. Use **A partir da
questão** para importar outro lote de até 20. Revise e remova itens antes de baixar o caderno.

O campo **Página inicial** permite ler duas páginas a partir do número informado, por
exemplo 3–4 para continuar depois de 1–2. Em branco, a importação direta mantém a leitura
de documentos de até 60 páginas; documentos maiores começam com as duas primeiras.
Uma capa ou introdução nesse trecho pode produzir zero questões, com aviso explícito.

A busca comum também processa PDFs encontrados no índice e um PDF vinculado a páginas
relacionadas que não produziram questões HTML. Uma referência oficial do ENEM 2024 foi
configurada para a consulta Matemática / ENEM 2024. Não há catálogo completo de concursos.
Os PDFs descobertos na busca geral são lidos inicialmente nas duas primeiras páginas.
Se não houver questões extraídas, a descoberta amplia uma vez para as seis primeiras
páginas, desde que ainda haja tempo no orçamento da busca. A importação manual com
**Página inicial** mantém exatamente a janela solicitada de duas páginas.
A referência do ENEM mantém a seleção de questões de matemática no caderno completo.

## O que é preservado

O PDFBox localiza marcadores numerados e identifica uma ou duas colunas. A ordem é coluna
esquerda, direita e página seguinte. Cada questão vira um ou mais recortes PNG a 144 dpi,
incluídos no HTML e no caderno A4. Assim, figuras, tabelas, fórmulas e a tipografia original
não precisam ser reconstruídas. Alternativas com imagens abaixo da última linha de texto
são preservadas até o próximo marcador, em vez de cortar no último texto detectado.

Os decodificadores JPEG2000 e JBIG2 acompanham o backend. Os recursos de imagem das páginas
selecionadas são decodificados antes da renderização: uma falha de leitura interrompe a
importação, evitando a exportação silenciosa de uma área vazia. Essa checagem inclui imagens
em XObjects e formulários aninhados; a revisão visual continua necessária para layouts especiais.

O texto extraído serve para busca e descrição acessível; a notação matemática nessa camada
pode perder a ordem. O recorte visual é a referência. A URL aponta à página original e o
título mantém o número original da questão. O caderno Mundi renumera a seleção de 1 a 20.

**PT-BR/EN-US não traduz o interior dos recortes.** Os avisos e o caderno podem mudar de
idioma, mas o texto que faz parte da imagem permanece como no original. A interface informa isso.

## Formatos e limites

- PDFs digitais, com texto selecionável, páginas verticais e layout consistente de uma ou duas colunas.
- Reconhece `QUESTÃO 123`, número isolado em negrito e questões numeradas com enunciado na mesma linha, com sequência consistente.
- Aceita questões abertas com comandos de atividade e questões objetivas com duas a cinco alternativas consecutivas. Uma alternativa isolada ou lacunas na sequência são rejeitadas.
- Interrompe a coleta em seções identificadas como respostas, resoluções, gabarito ou referências. Dentro de questões, corta marcadores explícitos de solução/resolução/resposta; redações não reconhecidas ainda exigem revisão.
- Omite questões que fazem referência explícita a outro exercício, evitando exportar atividades sem o contexto necessário.
- Omite referências a subitens ausentes (por exemplo, “itens c, d e g” sem esses itens no próprio bloco) e corta respostas identificadas por `Resp.`.
- Um título de lista dedicado ao assunto pode fornecer o filtro quando os enunciados não repetem o nome do capítulo. Títulos com vários assuntos não liberam a lista inteira: cada questão continua filtrada.
- Até 20 MB, 20 questões por lote e 40 segundos de extração entre operações. O total de páginas não rejeita mais um livro inteiro: documentos maiores que 60 páginas usam uma janela inicial de duas páginas.
- Em uma janela parcial, o último bloco sem próximo marcador é omitido, pois pode continuar na página seguinte. É possível repetir a importação a partir dessa página para obter o bloco completo.
- Até três segmentos de coluna por questão. Textos compartilhados, mudanças de layout e questões muito longas exigem conferência no original; não há interpretação semântica do contexto.
- Digitalizações sem camada textual não passam por OCR. PDFs protegidos, páginas rotacionadas e numeração ambígua não são contornados.
- Não há upload de arquivo local nesta versão; a entrada é um link público HTTPS.
- Não é possível garantir cobertura de todo PDF. O resultado pode ser parcial e os avisos devem ser revisados.

## Coleta e memória

O coletor respeita a mesma política de DNS público e robots.txt usada pelas páginas HTML.
Não segue redirecionamentos. Verifica MIME e `%PDF-`, limite de bytes e tempo de rede. PDFs
baixados usam cache de até 20 MB por dez minutos. A extração é serializada e os recortes têm
limites de 1 MB por imagem e 7 MB por importação, antes de Base64. O registro temporário de
questões continua limitado a 32 MB e 30 minutos; listas podem expirar antes por pressão de cache.
O arquivo ainda é baixado inteiro dentro do limite de 20 MB; a janela limita a leitura e
renderização das páginas, não o download. Timeouts e bloqueios da fonte continuam possíveis.

O servidor do INEP não forneceu seu certificado intermediário completo durante o teste.
O script Windows permite buscar **somente** o certificado emissor publicado em
`http://secure.globalsign.com/cacert/rnpicpedugr46ovtlsca2025.crt`, via AIA. A cadeia ainda
precisa ser validada contra as raízes confiáveis do JDK; não há SSL desativado ou certificados
adicionados ao sistema. Outros ambientes podem configurar as mesmas propriedades JVM:

```text
-Dcom.sun.security.enableAIAcaIssuers=true
-Dcom.sun.security.allowedAIALocations=http://secure.globalsign.com/cacert/rnpicpedugr46ovtlsca2025.crt
```

## API e verificação

```http
POST /api/v1/pdfs/import
Content-Type: application/json

{"url":"https://exemplo.org/prova.pdf","topic":"","firstQuestion":1}
```

Para ler um trecho de duas páginas, acrescente `"firstPage":3` (páginas 3–4).
O número deve estar entre 1 e 10000 e dentro do documento. A mesma questão conserva seu
identificador ao aparecer em janelas sobrepostas; o link aponta à página real do original.

Retorna o mesmo contrato de busca e registra os IDs para a exportação normal. Entradas
inválidas retornam 400, falha de extração/coleta retorna 422, importação concorrente retorna 429.
O frontend usa `/api/pdfs/import`, sem expor credenciais.

```powershell
npm run test:api
npm run build
python scripts/verify-pdf-import.py
```

O último comando acessa fontes reais, requer `pypdf` e os dois servidores. Importa até 20
questões de cada prova e exporta as três primeiras de cada uma para inspeção em `output/pdf/`.
Os PDFs de origem, extrações e renderizações de revisão ficam ignorados pelo Git. Os testes
unitários usam provas sintéticas autorais, sem dependência de rede.
