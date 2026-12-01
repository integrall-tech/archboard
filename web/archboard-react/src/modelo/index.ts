// Modelo do painel: os tipos gerados do esquema canônico (ADR-016), com nomes que não colidem com o
// contrato de widget (RFC-003, seção 3).
export type {
  Dashboard,
  Layout as DashboardLayout,
  Breakpoints as DashboardBreakpoints,
  Theme as DashboardTheme,
  Refresh as DashboardRefresh,
  Variable as DashboardVariable,
  Filter as DashboardFilter,
  Widget as DashboardWidget,
  Placement as WidgetPlacement,
  GridCell,
  WidgetData as WidgetDataBinding,
  Blueprint as DashboardBlueprint,
  WidgetParent,
  Interaction as WidgetInteraction,
  WidgetStyle as DashboardWidgetStyle,
} from './gerado/dashboard.v1';
