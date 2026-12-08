# Tradução PT-BR / EN-US

O botão no cabeçalho troca os textos da interface e traduz a seleção de exercícios. O PDF usa o idioma selecionado. Voltar ao português recupera o conteúdo original, sem retradução. A remoção de questões acompanha a seleção nos dois idiomas.

## Instalação local

Requer Python 3.12 de 64 bits. Na raiz, execute uma vez:

```powershell
npm run setup:translation
```

O script cria `.venv-translation`, instala CTranslate2 e SentencePiece e baixa dois modelos Argos 1.9 (aproximadamente 136 MB de download no total). Os arquivos têm versões e hashes SHA-256 fixados; a extração verifica os caminhos. Modelos e ambiente virtual ficam fora do Git.

Depois, em um terceiro terminal, além do Next e do Spring:

```powershell
npm run dev:translation
```

O worker escuta somente em `127.0.0.1:8090`. Não precisa de conta, chave de API ou serviço pago. Após a instalação dos modelos, a inferência não acessa serviços externos. A busca de exercícios continua precisando de internet.

Em Linux/macOS: crie um venv com Python 3.12, instale `translation/requirements.txt`, execute `python translation/setup.py` e `python translation/server.py`. O endereço do worker pode ser configurado no Spring pela propriedade `mundi.translation-url` (`MUNDI_TRANSLATION_URL`).

## Fluxo e limites

1. O Spring resolve os IDs no registro temporário de exercícios. O cliente não fornece HTML ao tradutor.
2. Apenas nós de texto são traduzidos. HTML, imagens, MathML, SVG, sobrescritos, subscritos e blocos de código permanecem intactos. O texto dentro das imagens não passa por OCR.
3. O worker segmenta textos longos, preserva lacunas (`_____`) e verifica a sequência de algarismos. Excesso de saída, texto vazio ou mudança numérica detectada interrompem a tradução, mantendo o original.
4. O texto traduzido entra no DOM como texto escapado, nunca como HTML gerado pelo modelo.
5. Cada tradução tem outro ID, idioma e referência ao ID original. O PDF recusa misturar questões em português com cabeçalho inglês.
6. Buscas digitadas em inglês são traduzidas para consultar as fontes em português. Os nomes das matérias conhecidas usam um mapeamento fixo.

Uma tradução por vez; cache limitado de 2.048 segmentos; até 100.000 caracteres por requisição; timeout de 180 segundos entre Spring e worker. Cancelar na interface descarta a resposta, mas pode não interromper inferência já iniciada. Uma publicação pública precisa de autenticação, limites por usuário e dimensionamento do worker.

**Qualidade:** é tradução automática de apoio, não revisão pedagógica. Pode haver erros de vocabulário, ambiguidade ou perda de contexto entre trechos separados por marcação. Traduzir exercícios de idiomas pode mudar seu objetivo. Revise o conteúdo antes de aplicar em aula. Valores escritos por extenso e significado matemático não são formalmente verificados. Títulos e URLs das fontes ficam no original para permitir conferência.

## Testes

```powershell
npm run test:api
.venv-translation/Scripts/python.exe -m unittest discover -s translation -p test_server.py
npm run build
python scripts/verify-translation-live.py
```

Os testes Java/Python usam fixtures e mocks. O último comando é opcional e usa os três serviços locais e fontes reais: consulta sistema solar, traduz a seleção, exporta um PDF e testa entradas inválidas/expiradas. Os resultados ficam em `tmp/`, ignorado pelo Git.

## Modelos e créditos

- Distribuição: [Argos Translate](https://github.com/argosopentech/argos-translate), pacotes `translate-pb_en-1_9` e `translate-en_pb-1_9`, no [repositório de modelos](https://data.argosopentech.com/argospm/v1/).
- Modelo original: Jörg Tiedemann e Santhosh Thottingal, *OPUS-MT — Building open translation services for the World*, EAMT 2020. Licença CC BY 4.0, conforme README dos pacotes. Mantido sem treinamento adicional; utilizado por CTranslate2 com quantização de execução int8.
- O conteúdo coletado não é usado para treinar os modelos.
