"""Generate the Bedrock server-form extension. Coordinates are percentages of the cloth."""
import json

GOLD = [0.851, 0.643, 0.255]
CREAM = [0.91, 0.847, 0.69]
TEXTURES = 'textures/kenkoku/'
COLLECTION = 'form_buttons'
LABEL = '#form_button_text'


def marker(code):
    return f'§0§2§6§b§{code:x}§r'


def rect(x, y, w, h):
    return dict(anchor_from='top_left', anchor_to='top_left',
                offset=[f'{x:g}%', f'{y:g}%'], size=[f'{w:g}%', f'{h:g}%'])


def visible(expression):
    return dict(binding_type='view', source_property_name=expression, target_property_name='#visible')


def contains(field, token):
    return f"(not (({field} - '{token}') = {field}))"


def screens(*ids):
    return [dict(binding_name='#title_text'),
            visible('(' + ' or '.join(contains('#title_text', marker(i)) for i in ids) + ')')]


def collection(field, target=None):
    binding = dict(binding_type='collection', binding_collection_name=COLLECTION, binding_name=field)
    if target:
        binding['binding_name_override'] = target
    return binding


def label(field, color=CREAM, scale=1):
    return dict(type='label', text=field, color=color, shadow=True, localize=False, layer=5,
                text_alignment='center', font_scale_factor=scale,
                bindings=[collection(field) if field == LABEL else dict(binding_name=field)])


def icon():
    return dict(type='image', layer=4, keep_ratio=True, bindings=[
        collection('#form_button_texture', '#texture'),
        collection('#form_button_texture_file_system', '#texture_file_system')])


def button(product=False):
    face = rect(11, 1, 78, 72) if product else rect(0, 0, 100, 100)
    controls = [{state: dict(type='image', texture=TEXTURES + state, **face)}
                for state in ('default', 'hover', 'pressed')]
    controls.append({'active': dict(type='image', texture=TEXTURES + 'active', layer=3,
                                    bindings=[collection(LABEL), visible(contains(LABEL, '§r§6'))], **face)})
    if product:
        controls.append({'icon': dict(**icon(), **rect(17, 6, 66, 61))})
    text = label(LABEL, GOLD if product else CREAM, 0.8 if product else 1)
    text.update(rect(0, 73, 100, 27) if product else rect(2, 2, 96, 96))
    controls.append({'caption': text})
    return {'$pressed_button_name': 'button.form_button_click', '$button_tts_name': LABEL,
            'controls': controls}


def control(name, role, box, product=False):
    key = 'product' if product else 'button'
    bindings = [dict(binding_type='collection_details', binding_collection_name=COLLECTION),
                collection(LABEL), visible(contains(LABEL, marker(role)))]
    return {f'{name}@server_form.kk_{key}': {'bindings': bindings, **rect(*box)}}


def grid(count, columns, x, y, width, height, gap=1):
    return [(x + (i % columns) * width, y + (i // columns) * height, width-gap, height-gap)
            for i in range(count)]


def rows(ids, boxes, product=False):
    children = []
    for i, box in enumerate(boxes):
        cell = control('choose', 0, box, product)
        contents = [cell]
        if product:
            preview = icon()
            preview.update(rect(13, 13, 14, 16))
            preview['bindings'] += [collection(LABEL), visible(contains(LABEL, marker(0)+'§6'))]
            contents.append({'selected_icon': preview})
        children.append({f'entry{i}': dict(type='panel', collection_index=i, controls=contents,
                                            size=['100%', '100%'])})
    return dict(type='collection_panel', collection_name=COLLECTION, bindings=screens(*ids),
                size=['100%', '100%'], controls=children)


def scroll(ids, box):
    return {'$show_background': False, '$scrolling_content': 'server_form.kk_text',
            '$scroll_size': [4, '100%'], '$scrolling_pane_size': ['100% - 5px', '100%'],
            '$scrolling_pane_offset': [0, 0], 'bindings': screens(*ids), **rect(*box)}


def definition(names):
    assert names == 'sales trade quest count warp countries manage inbox answer wallet'.split()
    names = names + ['wallet', 'manage']  # amount selection and invitation candidates
    shop = (0, 1, 2)
    # Only hide vanilla for exact, versioned layout tags supported by this pack.
    gate = screens(*range(len(names)))
    expr = gate[1]['source_property_name']
    gate[1] = visible(f'(not {expr})')
    factory = dict(type='panel', size=['100%', '100%'], factory=dict(
        name='server_form_factory', control_ids={'long_form': '@server_form.kk_root'}))
    actions = [control(f'tab{i}', i+1, (5+i*12, 2, 11.5, 9)) for i in range(3)]
    actions += [control(name, role, box) for role, (name, box) in enumerate([
        ('prev', (33, 88, 14, 9)), ('next', (53, 88, 14, 9)),
        ('less', (8, 64, 10, 10)), ('more', (22, 64, 10, 10)),
        ('count', (7, 88, 21, 9)), ('execute', (6, 76, 28, 10)),
        ('back', (67.5, 88, 12, 9)), ('close', (81, 88, 12, 9))], 4)]
    root = [{f'cloth{i}': dict(type='image', texture=TEXTURES+name, size=['100%', '100%'],
                              bindings=screens(i))} for i, name in enumerate(names)]
    root.append({'divider': dict(type='image', texture=TEXTURES+'gold', bindings=screens(*shop, 4),
                                 **rect(34.45, 15, 0.45, 71))})
    for key, ids, x in [('tab_title', (*shop, 6, 11), 42), ('title', (3, 4, 5, 7, 8, 9, 10), 6)]:
        title = label('#title_text', GOLD, 1.22)
        title['bindings'] = screens(*ids)
        root.append({key: dict(**title, **rect(x, 1, 94-x, 11))})
    for name, ids, box in [
            ('details', shop, (5, 30, 29, 33)), ('warp', (4,), (6, 20, 27, 55)),
            ('count', (3,), (9, 16, 82, 43)), ('countries', (5,), (8, 17, 84, 19)),
            ('members', (6,), (7, 14, 86, 68)), ('inbox', (7, 11), (7, 13, 86, 13)),
            ('answer', (8,), (8, 28, 84, 27)), ('wallet', (9, 10), (7, 14, 86, 15))]:
        root.append({f'{name}_scroll@common.scrolling_panel': scroll(ids, box)})
    root.extend([
        {'products': rows(shop, grid(24, 6, 36, 15, 10, 17.75, 0.35), True)},
        {'destinations': rows((4,), grid(5, 1, 35, 15, 60, 14))},
        {'counts': rows((3,), grid(5, 5, 8, 62, 17, 13))},
        {'countries': rows((5,), grid(3, 3, 9, 41, 28, 22, 2))},
        {'list': rows((11, 7, 9), grid(5, 1, 8, 30, 85, 11))},
        {'answer': rows((8,), grid(2, 2, 27, 58, 24, 13, 2))},
        {'amounts': rows((10,), grid(7, 4, 8, 38, 21, 17, 2))},
        {'actions': dict(type='panel', size=['100%', '100%'], collection_name=COLLECTION,
                         factory=dict(name='buttons', control_ids={'button': 'server_form.kk_actions'}),
                         bindings=[dict(binding_name='#form_button_contents', binding_name_override='#collection_length')])}
    ])
    body = label('#form_text')
    body.update(size=['100%', 'default'], anchor_from='top_middle', anchor_to='top_middle')
    return {
        'namespace': 'server_form',
        'main_screen_content': {'size': ['100%', '100%'], 'modifications': [
            dict(array_name='controls', operation='insert_back', value=[{'kk_factory': factory}])]},
        'long_form': {'modifications': [dict(array_name='bindings', operation='insert_back', value=gate)]},
        'kk_root': dict(type='panel', size=['170.667%y', '96%'], max_size=['96%', 315], layer=4,
                        bindings=screens(*range(len(names))), controls=[
                            {'canvas': dict(type='panel', size=['100%', '56.25%x'], max_size=[560, 315],
                                            controls=root)}]),
        'kk_text': dict(type='stack_panel', size=['100%', '100%c'], controls=[{'body': body}]),
        'kk_button@common.button': button(),
        'kk_product@common.button': button(True),
        'kk_actions': dict(type='panel', size=['100%', '100%'], controls=actions)
    }


def check_definition(ui):
    def walk(node):
        if isinstance(node, dict):
            if isinstance(node.get('controls'), list):
                keys = [next(iter(c)) for c in node['controls']]
                assert len(keys) == len({k.split('@')[0] for k in keys})
            for v in node.values(): walk(v)
        elif isinstance(node, list):
            for v in node: walk(v)
    walk(ui)
    gate = screens(*range(12))
    assert ui['kk_root']['bindings'] == gate
    assert all(marker(i) in gate[1]['source_property_name'] for i in range(12))
    gate[1] = visible(f"(not {gate[1]['source_property_name']})")
    assert ui['long_form']['modifications'][0]['value'] == gate
    canvas = ui['kk_root']['controls'][0]['canvas']['controls']
    blocks = {k.split('@')[0]: v for c in canvas for k, v in c.items()}
    counts = {'products': 24, 'destinations': 5, 'counts': 5, 'countries': 3,
              'list': 5, 'answer': 2, 'amounts': 7}
    for name, count in counts.items():
        rows = blocks[name]['controls']
        assert [r[f'entry{i}']['collection_index'] for i, r in enumerate(rows)] == list(range(count))
    actions = ui['kk_actions']['controls']
    assert len(actions) == 11
    for key in ('kk_button@common.button', 'kk_product@common.button'):
        assert ui[key]['$pressed_button_name'] == 'button.form_button_click'
    for i, action in enumerate(actions, 1):
        key, button = next(iter(action.items()))
        assert key.split('@', 1)[1] == 'server_form.kk_button'
        assert button['bindings'][0] == dict(binding_type='collection_details', binding_collection_name=COLLECTION)
        assert button['bindings'][-1] == visible(contains(LABEL, marker(i)))


if __name__ == '__main__':
    check_definition(definition('sales trade quest count warp countries manage inbox answer wallet'.split()))


def write(bed, page, names):
    bed.writestr('ui/server_form.json', json.dumps(definition(names), ensure_ascii=False, separators=(',', ':')))
    page.set_content('<div id="face"></div><style>body{margin:0;background:transparent}#face{width:32px;height:32px;box-sizing:border-box}</style>')
    for name, style in {
        'gold': 'background:#d9a441',
        'default': 'background:#575757;border:2px solid #111;box-shadow:inset 2px 2px #939393,inset -2px -2px #333',
        'hover': 'background:#6a6a6a;border:2px solid white;box-shadow:inset 2px 2px #b3b3b3,inset -2px -2px #3e3e3e',
        'pressed': 'background:#484848;border:2px solid #111;box-shadow:inset 2px 2px #333,inset -2px -2px #939393',
        'active': 'border:2px solid #d9a441;box-shadow:inset 0 0 0 2px #ffe9a4',
    }.items():
        face = page.locator('#face')
        face.evaluate('(el,css)=>el.style.cssText=css', style)
        bed.writestr(TEXTURES + name + '.png', face.screenshot(omit_background=True))
        if name == 'gold':
            continue
        bed.writestr(TEXTURES + name + '.json', json.dumps(dict(nineslice_size=2, base_size=[16, 16])))
