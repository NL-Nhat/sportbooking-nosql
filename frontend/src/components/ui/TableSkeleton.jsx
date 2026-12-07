import React from 'react';

export function TableSkeleton({ rows = 5, columns = 6 }) {
  return (
    <div style={{ padding: '16px 20px', display: 'flex', flexDirection: 'column', gap: '14px' }} aria-busy="true" aria-label="Đang tải dữ liệu">
      {Array.from({ length: rows }).map((_, rowIdx) => (
        <div
          key={rowIdx}
          style={{
            display: 'grid',
            gridTemplateColumns: `repeat(${columns}, minmax(0, 1fr))`,
            gap: '16px',
            alignItems: 'center',
            padding: '10px 0',
            borderBottom: rowIdx < rows - 1 ? '1px solid var(--sb-border-subtle)' : 'none'
          }}
        >
          {Array.from({ length: columns }).map((__, colIdx) => (
            <div
              key={colIdx}
              className="sb-skeleton-line"
              style={{ width: colIdx === 0 ? '85%' : colIdx === columns - 1 ? '60%' : '72%' }}
            />
          ))}
        </div>
      ))}
    </div>
  );
}

export default TableSkeleton;
