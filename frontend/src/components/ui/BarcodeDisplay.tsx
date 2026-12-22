import { useEffect, useRef } from 'react';
import JsBarcode from 'jsbarcode';

interface BarcodeDisplayProps {
  value: string;
  height?: number;
  width?: number;
  fontSize?: number;
  displayValue?: boolean;
  className?: string;
}

export function BarcodeDisplay({
  value,
  height = 54,
  width = 1.6,
  fontSize = 13,
  displayValue = true,
  className,
}: BarcodeDisplayProps) {
  const svgRef = useRef<SVGSVGElement | null>(null);

  useEffect(() => {
    if (!svgRef.current || !value) return;
    try {
      JsBarcode(svgRef.current, value, {
        format: 'CODE128',
        lineColor: '#0f172a',
        background: '#ffffff',
        width,
        height,
        fontSize,
        displayValue,
        margin: 6,
      });
    } catch {
      // Fallback an toàn nếu mã chứa ký tự không hợp lệ
    }
  }, [value, height, width, fontSize, displayValue]);

  return <svg ref={svgRef} className={className} />;
}
