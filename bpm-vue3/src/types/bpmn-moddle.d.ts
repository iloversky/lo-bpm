declare module 'bpmn-moddle' {
  export interface BpmnModdleParseResult {
    rootElement: Record<string, unknown>
    warnings: Array<{ message: string }>
  }

  export class BpmnModdle {
    constructor(extensions?: Record<string, unknown>)
    fromXML(xml: string, options?: Record<string, unknown>): Promise<BpmnModdleParseResult>
    toXML(element: unknown, options?: Record<string, unknown>): Promise<{ xml: string }>
  }
}