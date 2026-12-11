(() => {
    const container = document.querySelector('#diagram');

    function roundRectangles(svg, selector, radius) {
        for (const rect of svg.querySelectorAll(selector)) {
            // Keep Mermaid's own geometry for shapes that already have rounded corners.
            if (Number(rect.getAttribute('rx')) || Number(rect.getAttribute('ry'))) continue;
            rect.setAttribute('rx', radius);
            rect.setAttribute('ry', radius);
        }
    }

    function polishBlockArrows(svg) {
        for (const marker of svg.querySelectorAll('marker.block[id$="-pointEnd"], marker.block[id$="-pointStart"]')) {
            marker.setAttribute('markerWidth', '7');
            marker.setAttribute('markerHeight', '5');
            marker.firstElementChild.style.strokeWidth = '0';
        }
        for (const path of svg.querySelectorAll('path[data-edge][marker-end]')) {
            // Mermaid can end a block connector with a zero-length segment. Give SVG
            // decoders an explicit tangent so vertical arrowheads follow the connector.
            const length = path.getTotalLength();
            if (length < 0.25) continue;
            const end = path.getPointAtLength(length);
            const before = path.getPointAtLength(length - 0.2);
            const x = end.x + (end.x - before.x) / 4;
            const y = end.y + (end.y - before.y) / 4;
            path.setAttribute('d', path.getAttribute('d') + ' L' + x.toFixed(3) + ',' + y.toFixed(3));
        }
    }

    function replaceHtmlLabels(svg) {
        // These renderers emit HTML labels even when htmlLabels is disabled.
        for (const foreign of svg.querySelectorAll('.em-box > foreignObject, .venn-text-node-fo')) {
            const label = foreign.querySelector('span');
            if (!label) continue;

            const { fontFamily, fontSize, fontWeight, color } = getComputedStyle(label);
            const lineHeight = parseFloat(fontSize) * 1.2;
            const width = foreign.width.baseVal.value;
            const height = foreign.height.baseVal.value;
            const centerX = foreign.x.baseVal.value + width / 2;
            const centerY = foreign.y.baseVal.value + height / 2;
            const group = document.createElementNS(svg.namespaceURI, 'g');
            group.setAttribute('fill', color);
            group.setAttribute('font-family', fontFamily);
            group.setAttribute('font-size', fontSize);
            group.setAttribute('text-anchor', 'middle');
            label.innerText.trim().split(/\n+/).forEach((line, index) => {
                const text = document.createElementNS(svg.namespaceURI, 'text');
                text.setAttribute('y', index * lineHeight);
                text.setAttribute('font-weight', index === 0 && label.querySelector('b') ? 'bold' : fontWeight);
                text.textContent = line;
                group.append(text);
            });
            foreign.replaceWith(group);
            const bounds = group.getBBox();
            const scale = Math.min(1, width / (bounds.width || 1), height / (bounds.height || 1));
            const y = centerY - (bounds.y + bounds.height / 2) * scale;
            group.setAttribute('transform', 'translate(' + centerX + ' ' + y + ') scale(' + scale + ')');
        }
    }

    function fitPacket(svg) {
        const fields = Array.from(svg.querySelectorAll('rect.packetBlock'));
        if (!fields.length) return;

        const left = Math.min(...fields.map(field => field.x.baseVal.value));
        const right = Math.max(...fields.map(field => field.x.baseVal.value + field.width.baseVal.value));
        const title = svg.querySelector('.packetTitle');
        if (title) title.setAttribute('x', (left + right) / 2);

        for (const label of svg.querySelectorAll('.packetLabel, .packetTitle')) {
            if (!label.textContent.trim() || label.getAttribute('dominant-baseline') !== 'middle') continue;
            // Resolve the centered baseline for native SVG decoders.
            const center = label.y.baseVal.getItem(0).value;
            label.removeAttribute('dominant-baseline');
            const bounds = label.getBBox();
            label.setAttribute('y', center * 2 - bounds.y - bounds.height / 2);
        }

        // The generated viewport reserves a row's full bit count even for a 16-bit
        // instruction. Fit the actual fields, bit indices and title instead.
        const bounds = svg.getBBox();
        const pad = 5;
        svg.setAttribute('viewBox', [
            bounds.x - pad, bounds.y - pad, bounds.width + 2 * pad, bounds.height + 2 * pad,
        ].join(' '));
    }

    window.renderMermaid = async (id, configJson, code) => {
        let result = ['', 0, 0];
        try {
            mermaid.initialize(JSON.parse(configJson));
            const rendered = await mermaid.render('mermaid-svg-' + id, code.trim());
            container.innerHTML = rendered.svg;
            const svg = container.querySelector(':scope > svg');
            roundRectangles(svg, '.node > rect.basic, .actor-top, .actor-bottom, rect.note', 6);
            roundRectangles(svg, '.cluster > rect', 9);
            roundRectangles(svg, 'rect.packetBlock, rect.task', 4);
            if (rendered.diagramType === 'block') polishBlockArrows(svg);
            if (rendered.diagramType === 'packet') fitPacket(svg);
            replaceHtmlLabels(svg);

            const box = svg.viewBox.baseVal;
            const bounds = svg.getBoundingClientRect();
            const width = box.width || bounds.width;
            const height = box.height || bounds.height;
            if (!width || !height) throw new Error('Empty Mermaid diagram');
            if (!svg.hasAttribute('viewBox')) svg.setAttribute('viewBox', '0 0 ' + width + ' ' + height);
            svg.setAttribute('width', width);
            svg.setAttribute('height', height);
            svg.style.removeProperty('max-width');
            result = [svg.outerHTML, width, height];
        } catch {
            // Invalid or incomplete source follows the preview error path.
        } finally {
            container.replaceChildren();
            AndroidInterface.onRendered(id, ...result);
        }
    };
})();
