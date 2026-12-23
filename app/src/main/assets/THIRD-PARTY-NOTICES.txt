# Third-party components

- ZXing core 3.5.4 (ZXing contributors), Apache-2.0: https://github.com/zxing/zxing
- Tesseract4Android 4.9.0, Copyright 2019 Adaptech s.r.o., Robert Pösel, Apache-2.0: https://github.com/adaptech-cz/Tesseract4Android. Native dependencies include Tesseract OCR 5.5.1 (Apache-2.0), Leptonica 1.85.0 (BSD-2-Clause), libjpeg v9f (IJG license), libpng 1.6.48 (libpng license). See upstream links and licence notices: https://github.com/adaptech-cz/Tesseract4Android#dependencies.
- Tesseract language data (rus/eng/fra/ita/spa/por/deu), Apache-2.0: https://github.com/tesseract-ocr/tessdata_fast. Language files are redistributed unchanged.
- Manrope and Playfair Display, SIL Open Font License 1.1. Full upstream notices are included alongside the font files in the assets.
- Data sources and their independent terms: [DATA-LICENSES.md](DATA-LICENSES.md). No rights to retailer or catalogue marks are claimed.
- Apache 2.0 text: [APACHE-2.0.txt](app/src/main/assets/APACHE-2.0.txt).

The repository owner has not chosen an additional blanket licence for the application-specific source code. Third-party licence texts and obligations remain in force.

- GitHub mark from Primer Octicons (MIT): https://github.com/primer/octicons; original icon used to identify the linked GitHub profile. GitHub trademarks remain with GitHub.

- ONNX Runtime Android 1.32.0 (Microsoft, MIT): https://github.com/microsoft/onnxruntime/tree/v1.32.0. Full license and upstream third-party notices included.
- Meta PE-Core-B16-224 vision INT8 model (Apache-2.0): https://huggingface.co/facebook/PE-Core-B16-224 ; pinned ONNX export https://huggingface.co/onnx-community/PE-Core-B16-224-ONNX/tree/7668f1df203c393f95310563ff999bfc8fd627b4 . Quantized vision export only, SHA256 a3bffe0c7074fe0f37ae3fe9182b41f18fade137e060f6f21c93fbfaac01fc99. No text model. Original user images stay local. Model loaded solely for visual candidate retrieval, no independent guarantee of product identity or vintage.


- PP-OCRv5 mobile detector and Latin/East Slavic recognizers (PaddlePaddle, Apache-2.0), https://github.com/PaddlePaddle/PaddleOCR and https://www.paddleocr.ai/main/en/version3.x/algorithm/PP-OCRv5/PP-OCRv5_multi_languages.html. Verified ONNX exports from RapidOCR's official pinned model registry: https://github.com/RapidAI/RapidOCR/blob/main/python/MODEL_LICENSES.md . Model registry SHA256 pinned in build.gradle; character dictionaries extracted unchanged from embedded ONNX metadata. Android detector postprocessing is an independent bounded implementation; Tesseract fallback remains available.
