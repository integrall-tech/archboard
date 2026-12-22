// API pública do @archbase/archboard-react.
export { ArchBoardProvider, useArchBoard, useTranslator, PROVIDER_MISSING } from './provider/ArchBoardProvider';
export type { ArchBoardProviderProps, ArchBoardContextValue } from './provider/ArchBoardProvider';

export { createApiClient, problemMessage } from './api/cliente';
export type { ApiClient, ApiClientOptions, RequestOptions, TokenSource, StreamTarget, StreamOptions } from './api/cliente';
export type { StreamEvent } from './api/sse';
export { ArchBoardProblem, CLIENT_ERROR, isProblem } from './api/problema';
export type { Release, ReleaseTarget, DataRequest, DataResponse, DataField } from './api/tipos';

export { createTranslator, localeChain, BUNDLED_LOCALES, DEFAULT_LOCALE } from './i18n/i18n';
export type { Messages, Translator, TranslatorOptions, TranslationParams } from './i18n/i18n';

export type * from './contrato/widget';
export { resolveText } from './contrato/texto';

export { createWidgetRegistry, WidgetRegistryError, REGISTRY_ERROR } from './registro/registro';
export type { WidgetRegistry, AnyWidgetDefinition } from './registro/registro';
export { builtinWidgets } from './registro/catalogo';
export { WidgetFrame, widgetProps } from './widget/WidgetFrame';
export type { WidgetFrameProps, FrameState } from './widget/WidgetFrame';
export type * from './modelo';

export { DashboardViewer, useDashboardVariables, SUPPORTED_SCHEMA_VERSION } from './visualizador/DashboardViewer';
export type { DashboardViewerProps } from './visualizador/DashboardViewer';
export type { NavigateRequest } from './blueprint/motor';
export { DashboardDisplay, tokenFromHash, DISPLAY_ENDED_CODES } from './visualizador/DashboardDisplay';
export type { DashboardDisplayProps } from './visualizador/DashboardDisplay';
export { DashboardSnapshot, ticketFromHash, SNAPSHOT_READY_ATTRIBUTE, SNAPSHOT_ERROR_ATTRIBUTE } from './visualizador/DashboardSnapshot';
export type { DashboardSnapshotProps } from './visualizador/DashboardSnapshot';
export { interpolate, resolveParams } from './visualizador/variaveis';
export type { VariableValues } from './visualizador/variaveis';

export { resolveTheme, resolveScheme } from './tema/resolver';
export { BUILTIN_PALETTES, DEFAULT_PALETTE, resolvePalette } from './tema/paletas';
export type { Palette, PaletteSet } from './tema/paletas';
export { themeTokens } from './tema/tokens';
export { chartTheme, tableTheme } from './tema/grafico';

export { DashboardEditor } from './editor/DashboardEditor';
export type { DashboardEditorProps } from './editor/DashboardEditor';
export type { DashboardDraft, EditorSettings } from './api/tipos';

export { DashboardList, newGridDashboard } from './telas/ListaDePaineis';
export type { DashboardListProps } from './telas/ListaDePaineis';
export { DashboardSchedules } from './telas/AgendasDoPainel';
export type { DashboardSchedulesProps } from './telas/AgendasDoPainel';
export type { ScheduleInfo, ScheduleRequest, ScheduleOptions, DeliveryInfo } from './api/tipos';
export type { DashboardSummary, DisplayLinkInfo, DisplayLinkRequest, CreatedDisplayLink, AssetInfo,
  TemplateSummary, AppliedTemplate, SaveTemplateRequest, TemplateInfo, PackageReport, PackageChoice, PackageImportResult, MeInfo } from './api/tipos';
export { DatasetCatalog } from './telas/CatalogoDeDatasets';
export { TemplateGallery } from './telas/GaleriaDeTemplates';
export type { TemplateGalleryProps } from './telas/GaleriaDeTemplates';
export type { DatasetInfo, DatasetDocument, ConnectionInfo, ConnectionKind, ConnectionRequest } from './api/tipos';
export { TenantSettings } from './telas/ParametrosDoTenant';
export { UserRoles } from './telas/UsuariosEPapeis';
export type { SettingInfo, SettingType } from './api/tipos';
export { DEFAULT_ICONS } from './icones/nomes';
export type { ArchBoardIconName, ArchBoardIcons } from './icones/nomes';
