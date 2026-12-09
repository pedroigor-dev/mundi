# Propostas de redação

Ao informar **Redação** ou **Produção textual**, a busca mantém a intenção de escrita
nas três consultas ao buscador. Não substitui a tarefa por questões objetivas de
geografia ou ciências sobre o mesmo tema. Os temas continuam livres: não foi criado
um catálogo de assuntos ou de URLs para essa modalidade.

O extrator HTML reconhece um comando como “redija”, “escreva” ou “produza” associado
a um texto, carta ou outro gênero. Preserva os blocos de textos motivadores antes
ou depois do comando, as referências presentes e as imagens permitidas pelo coletor.
Quando o tema está num título separado após o comando, esse título também acompanha
a proposta. A exportação usa o rótulo **PROPOSTA** e permite quebra entre páginas.
Imagens WebP são convertidas para PNG pelo decodificador local. Quando o servidor omite
o MIME, o coletor exige uma assinatura raster conhecida; os limites de bytes, dimensões,
DNS público e robots.txt continuam ativos.

Redações-modelo, gabaritos, dicas, comentários e navegação não fazem parte da atividade.
Se o comando exige textos motivadores que não foram reconhecidos, ou uma imagem não
pôde ser preservada, a página permanece como link de consulta. Não são inventados
textos de apoio, propostas, números ou citações para preencher um resultado vazio.

## Limites

- Uma proposta por página reconhecida, com até 65 blocos e 18 mil caracteres.
- Português; a tradução usa o fluxo geral de tradução do Mundi.
- O filtro de tema permite correspondência parcial de dois terços dos termos, com
  pelo menos duas palavras em comum, quando a correspondência completa não existe.
  Isso não substitui revisão pedagógica de pertinência ao tema.
- O reconhecimento depende da estrutura HTML. Catálogos, páginas bloqueadas, mídia
  externa não autorizada e formatos não reconhecidos continuam como links.
- Propostas em PDF ainda ficam como links nessa modalidade: o extrator de questões
  numeradas não delimita com segurança a coletânea de uma proposta de redação.
- O site de origem pode publicar conteúdo incompleto ou incorreto. A extração não
  verifica a veracidade das afirmações nos textos motivadores.

## Verificação

`python scripts/verify-search-provider.py --suite essay` executa buscas reais por
**Meio ambiente e sustentabilidade** e **Inclusão digital**, exige propostas HTML,
exporta amostras e registra os resultados em `output/pdf/essay-verification/`.
É necessário manter backend, frontend e SearXNG ativos e ter `pypdf` instalado.

Fixtures autorais cobrem textos antes/depois do comando, tema em título separado,
imagens, blocos aninhados sem duplicação, descarte de redações prontas, ausência de
textos de apoio, assuntos não relacionados e uma proposta longa no PDF.
