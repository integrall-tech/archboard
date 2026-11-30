# Tasks: add-templates-packages-server

## 1. Templates

- [ ] 1.1 Modelo de template sem tenant, com miniatura e categoria
- [ ] 1.2 Carga de templates de produto por arquivo ou bean do hospedeiro
- [ ] 1.3 Salvar painel como template do tenant
- [ ] 1.4 Aplicar template com relatório de datasets presentes e ausentes
- [ ] 1.5 Galeria de templates no designer e na lista de painéis

## 2. Pacotes

- [ ] 2.1 Exportação: manifesto, painéis, definições de dataset sem segredo, recursos
- [ ] 2.2 Leitura segura do ZIP: tamanho máximo, caminhos, taxa de compressão, tipos de arquivo
- [ ] 2.3 `POST /packages/analyze` com relatório de novos, conflitos, datasets ausentes e migrações
- [ ] 2.4 `POST /packages/import` transacional, com escolha por painel
- [ ] 2.5 Tela de importação com relatório

## 3. Modo serviço

- [ ] 3.1 Módulo `archboard-server` com `ScopeResolver` por JWT e emissores configuráveis
- [ ] 3.2 Aplicação web própria usando só o que `archboard-react` exporta
- [ ] 3.3 Telas de administração: usuários e papéis vindos do token, conexões, hosts permitidos, IA, limites
- [ ] 3.4 Imagem Docker, verificação de saúde e documentação de implantação
- [ ] 3.5 Incorporação por iframe com token de curta duração e lista de origens permitidas
- [ ] 3.6 `AssetStore` e API `/assets` por tenant (imagens e fontes), com a suíte de contrato da interface
- [ ] 3.7 Widget `image` só com arquivos do `/assets` (RFC-003, seção 4.1)
- [ ] 3.8 Widget `iframe`: origem conferida contra `widgets.iframe-allowed-origins` no núcleo, ao salvar e ao publicar, e de novo no visualizador

## 4. Testes

- [ ] 4.1 Ida e volta: exportar de um tenant e importar em outro
- [ ] 4.2 Pacotes maliciosos: caminho fora da raiz, compressão excessiva, tipo de arquivo proibido
- [ ] 4.3 Importação de pacote com `formatVersion` anterior
- [ ] 4.4 E2E do modo serviço com token de dois tenants
