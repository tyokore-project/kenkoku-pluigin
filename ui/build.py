"""Render only the project-owned cloth and SVG crests. No product art."""
import json
import sys
import bedrock
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
from playwright.sync_api import sync_playwright

screens = 'sales trade quest count warp countries manage inbox answer wallet'.split()
out = Path('target/ui')
out.mkdir(parents=True, exist_ok=True)
providers = [dict(type='space', advances={'\ue120': -1, '\ue121': 15, '\ue122': -15})]
with sync_playwright() as pw, ZipFile(out/'java.zip','w',ZIP_DEFLATED) as java, ZipFile(out/'bedrock.mcpack','w',ZIP_DEFLATED) as bed:
    browser = pw.chromium.launch()
    page = browser.new_page(device_scale_factor=0.5)
    page.goto(Path(sys.argv[1]).resolve().as_uri())
    page.add_style_tag(content='.frame{width:640px}.game > :not(svg,.cloth){display:none!important}')
    for index, name in enumerate(screens):
        page.evaluate("""name => document.querySelectorAll('[id^="mark-"]').forEach(
            el => el.style.display = el.id === 'mark-'+name ? '' : 'none')""", name)
        png = page.locator('.game').screenshot()
        assert int.from_bytes(png[16:20],'big') == 320
        java.writestr(f'assets/kenkoku/textures/ui/{name}.png',png)
        bed.writestr(f'textures/kenkoku/{name}.png',png)
        providers.append(dict(type='bitmap',file=f'kenkoku:ui/{name}.png',height=180,ascent=8,chars=[chr(0xe100+2*index)+chr(0xe101+2*index)]))
    page.evaluate("""() => {
        const svg = document.querySelector('.cloth svg');
        const icon = svg.cloneNode(true);
        icon.querySelectorAll('[id^="mark-"]').forEach(el => el.style.display = el.id === 'mark-sales' ? '' : 'none');
        icon.setAttribute('viewBox', '-20 -20 40 40');
        icon.setAttribute('fill', '#d9a441');
        icon.style.cssText = 'width:80px;height:80px;display:block';
        document.body.replaceChildren(icon);
        document.body.style.background = 'transparent';
    }""")
    icon = page.locator('svg').screenshot(omit_background=True)
    java.writestr('assets/kenkoku/textures/item/seal.png', icon)
    java.writestr('assets/kenkoku/items/seal.json',json.dumps(dict(model=dict(type='minecraft:model',model='kenkoku:item/seal'))))
    java.writestr('assets/kenkoku/models/item/seal.json',json.dumps(dict(parent='minecraft:item/generated',textures=dict(layer0='kenkoku:item/seal'))))
    bed.writestr('textures/items/kenkoku_seal.png',icon)
    bed.writestr('textures/item_texture.json',json.dumps(dict(resource_pack_name='kenkoku',texture_name='atlas.items',
        texture_data=dict(kenkoku_seal=dict(textures='textures/items/kenkoku_seal')))))
    mapping = dict(type='definition',model='kenkoku:seal',bedrock_identifier='kenkoku:seal',
        display_name='商店の紋章',bedrock_options=dict(icon='kenkoku_seal'))
    (out/'seal.json').write_text(json.dumps(dict(format_version=2,items={'minecraft:paper':[mapping]}),indent=2))
    bedrock.write(bed, page, screens)
    browser.close()
    java.writestr('assets/kenkoku/font/cloth.json',json.dumps(dict(providers=providers)))
    java.writestr('pack.mcmeta',json.dumps(dict(pack=dict(description='Kenkoku UI',min_format=[97,0],max_format=[97,1]))))
    bed.writestr('manifest.json',json.dumps(dict(format_version=2,header=dict(name='Kenkoku UI',description='Kenkoku UI',
        uuid='8cd655c1-8ed7-4164-888f-2461e8c8d125',version=[1,1,0],min_engine_version=[1,21,0]),
        modules=[dict(type='resources',uuid='eec2a6ab-dcc9-48cd-b7c7-8b08eecb76f8',version=[1,1,0])])))

with ZipFile(out/'java.zip') as java, ZipFile(out/'bedrock.mcpack') as bed:
    assert java.testzip() is None and bed.testzip() is None
    for name in screens:
        assert java.read(f'assets/kenkoku/textures/ui/{name}.png') == bed.read(f'textures/kenkoku/{name}.png')
    atlas = json.loads(bed.read('textures/item_texture.json'))['texture_data']
    seal = json.loads((out/'seal.json').read_text())['items']['minecraft:paper'][0]
    texture = atlas[seal['bedrock_options']['icon']]['textures']
    assert java.read('assets/kenkoku/textures/item/seal.png') == bed.read(texture + '.png')

    ui = json.loads(bed.read('ui/server_form.json'))
    gate = ui['kk_root']['bindings'][-1]['source_property_name']
    vanilla = ui['long_form']['modifications'][0]['value'][-1]
    assert vanilla == bedrock.visible(f'(not {gate})')
    assert all(bedrock.marker(i) in gate for i in range(12))
    canvas = ui['kk_root']['controls'][0]['canvas']
    controls = {key.split('@')[0]: value for child in canvas['controls'] for key, value in child.items()}
    assert len(controls) == len(canvas['controls'])
    assert [row[f'entry{i}']['collection_index'] for i, row in enumerate(controls['products']['controls'])] == list(range(24))
    for i, action in enumerate(ui['kk_actions']['controls'], 1):
        button = next(iter(action.values()))
        assert bedrock.marker(i) in button['bindings'][-1]['source_property_name']
